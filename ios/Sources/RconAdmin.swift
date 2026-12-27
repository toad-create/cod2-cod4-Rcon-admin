import Foundation
import Security
import SwiftUI

private enum RconPasswords {
    private static let service = "hu.vtmk.codrcon.password"

    private static func query(_ id: UUID) -> [String: Any] {
        [kSecClass as String: kSecClassGenericPassword,
         kSecAttrService as String: service,
         kSecAttrAccount as String: id.uuidString]
    }

    static func read(_ id: UUID) throws -> String {
        var request = query(id)
        request[kSecReturnData as String] = true
        request[kSecMatchLimit as String] = kSecMatchLimitOne
        var item: CFTypeRef?
        let status = SecItemCopyMatching(request as CFDictionary, &item)
        if status == errSecItemNotFound { return "" }
        guard status == errSecSuccess else { throw RconFailure.storage(status) }
        return (item as? Data).flatMap { String(data: $0, encoding: .utf8) } ?? ""
    }

    static func save(_ password: String, for id: UUID) throws {
        if password.isEmpty {
            try delete(id)
            return
        }
        let request = query(id)
        let data = Data(password.utf8)
        let update = [kSecValueData as String: data]
        var status = SecItemUpdate(request as CFDictionary, update as CFDictionary)
        if status == errSecItemNotFound {
            var item = request
            item[kSecValueData as String] = data
            item[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
            status = SecItemAdd(item as CFDictionary, nil)
        }
        guard status == errSecSuccess else { throw RconFailure.storage(status) }
    }

    static func delete(_ id: UUID) throws {
        let status = SecItemDelete(query(id) as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else {
            throw RconFailure.storage(status)
        }
    }
}

@MainActor
final class RconAdmin: ObservableObject {
    @Published private(set) var profiles: [RconProfile] = []
    @Published private(set) var selectedID: UUID?
    @Published private(set) var busy = false
    @Published private(set) var players: [RconPlayer] = []
    @Published private(set) var hasStatus = false
    @Published private(set) var console = ""
    @Published var error: String?
    @Published var language: String {
        didSet { defaults.set(language, forKey: "rcon.language") }
    }

    private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        language = defaults.string(forKey: "rcon.language") ??
            (Locale.preferredLanguages.first?.hasPrefix("hu") == true ? "hu" : "en")
        if let data = defaults.data(forKey: "rcon.profiles"),
           let stored = try? JSONDecoder().decode([RconProfile].self, from: data) {
            profiles = stored
        }
        let saved = defaults.string(forKey: "rcon.selected").flatMap(UUID.init(uuidString:))
        selectedID = profiles.first(where: { $0.id == saved })?.id ?? profiles.first?.id
    }

    var selected: RconProfile? { profiles.first { $0.id == selectedID } }
    func t(_ hu: String, _ en: String) -> String { language == "hu" ? hu : en }

    func password(for profile: RconProfile) throws -> String { try RconPasswords.read(profile.id) }

    func select(_ id: UUID) {
        guard !busy, id != selectedID, profiles.contains(where: { $0.id == id }) else { return }
        selectedID = id
        players = []
        hasStatus = false
        console = ""
        defaults.set(id.uuidString, forKey: "rcon.selected")
    }

    func save(_ profile: RconProfile, password: String) throws {
        guard !profile.host.isEmpty, !profile.host.contains("/"),
              !profile.host.contains(where: \.isWhitespace), profile.port != 0 else {
            throw RconFailure.invalidHost
        }
        if !password.isEmpty { _ = try RconProtocol.packet(password: password, command: "status") }
        try RconPasswords.save(password, for: profile.id)
        if let i = profiles.firstIndex(where: { $0.id == profile.id }) {
            if profiles[i].host != profile.host || profiles[i].port != profile.port ||
                profiles[i].game != profile.game {
                players = []
                hasStatus = false
                console = ""
            }
            profiles[i] = profile
        } else {
            profiles.append(profile)
        }
        persist()
        select(profile.id)
    }

    func delete(_ profile: RconProfile) {
        guard !busy else { return }
        do {
            try RconPasswords.delete(profile.id)
            profiles.removeAll { $0.id == profile.id }
            persist()
            if selectedID == profile.id {
                selectedID = nil
                players = []
                hasStatus = false
                console = ""
                defaults.removeObject(forKey: "rcon.selected")
                if let first = profiles.first { select(first.id) }
            }
        } catch { self.error = message(error) }
    }

    func status() {
        operate { profile, password in
            self.players = []
            self.hasStatus = false
            guard let reply = try await self.send("status", to: profile, password: password) else { return }
            self.players = RconProtocol.players(in: reply)
            self.hasStatus = true
        }
    }

    func command(_ text: String) {
        operate { profile, password in
            _ = try await self.send(text, to: profile, password: password)
        }
    }

    func launch(map: String, mode: String) {
        guard let profile = selected, profile.availableMaps.contains(map), profile.game.modes.contains(mode) else { return }
        operate { profile, password in
            _ = try await self.send("g_gametype \(mode)", to: profile, password: password)
            try await Task.sleep(nanoseconds: 300_000_000)
            _ = try await self.send("map \(map)", to: profile, password: password)
        }
    }

    func moderate(_ player: RconPlayer, ban: Bool) {
        operate { profile, password in
            guard let reply = try await self.send("status", to: profile, password: password) else { return }
            self.players = RconProtocol.players(in: reply)
            self.hasStatus = true
            guard self.players.contains(where: { $0.slot == player.slot && $0.name == player.name }) else {
                self.error = self.t("A játékoslista közben megváltozott.", "The player list has changed.")
                return
            }
            _ = try await self.send("\(ban ? "banClient" : "clientkick") \(player.slot)", to: profile, password: password)
            if let current = try await self.send("status", to: profile, password: password) {
                self.players = RconProtocol.players(in: current)
            }
        }
    }

    func fetchMaps() {
        operate { profile, password in
            let rotation = try await self.send("sv_mapRotation", to: profile, password: password) ?? ""
            let current = try await self.send("sv_mapRotationCurrent", to: profile, password: password) ?? ""
            let files = try await self.send("dir maps/mp", to: profile, password: password) ?? ""
            let maps = RconProtocol.maps(in: rotation + "\n" + current, directory: files)
            guard !maps.isEmpty else {
                self.error = self.t("A szerver válaszában nincs pálya.", "No maps were found in the server response.")
                return
            }
            if let i = self.profiles.firstIndex(where: { $0.id == profile.id }) {
                self.profiles[i].maps = maps
                self.persist()
            }
        }
    }

    func clearConsole() { console = "" }

    private func operate(_ work: @escaping (RconProfile, String) async throws -> Void) {
        guard !busy, let profile = selected else { return }
        busy = true
        Task {
            defer { busy = false }
            do { try await work(profile, try password(for: profile)) }
            catch { self.error = message(error) }
        }
    }

    @discardableResult
    private func send(_ text: String, to profile: RconProfile, password: String) async throws -> String? {
        let privateCommand = text.lowercased().contains("rconpassword") || text.lowercased().contains("rcon_password")
        append("> " + (privateCommand ? "••••" : text))
        let response = try await RconClient.command(profile: profile, password: password, text: text)
        if let response, !response.isEmpty {
            if RconProtocol.authError(response) { throw RconFailure.server(t("Hibás RCON-jelszó, vagy nincs beállítva a szerveren.", "Invalid RCON password, or RCON is not enabled.")) }
            append(privateCommand ? "••••" : response.replacingOccurrences(of: password, with: "••••"))
        } else {
            append(t("Elküldve. A szerver nem küldött szöveges választ.", "Sent. The server returned no text."))
        }
        return response
    }

    func message(_ error: Error) -> String {
        switch error {
        case RconFailure.invalidHost:
            return t("Adj meg érvényes gépnevet vagy IP-címet és portot.", "Enter a valid host or IP address and port.")
        case RconFailure.invalidPassword:
            return t("Adj meg RCON-jelszót. A jelszó egy szó legyen.", "Enter a single-word RCON password.")
        case RconFailure.invalidCommand:
            return t("Adj meg egysoros RCON-parancsot.", "Enter a single-line RCON command.")
        case RconFailure.timeout:
            return t("Nem sikerült kapcsolódni a szerverhez.", "Could not connect to the server.")
        case RconFailure.storage(let status):
            return t("A Kulcskarika hibát jelzett (\(status)).", "Keychain returned an error (\(status)).")
        case RconFailure.server(let text): return text
        default: return error.localizedDescription
        }
    }

    private func persist() {
        if let data = try? JSONEncoder().encode(profiles) { defaults.set(data, forKey: "rcon.profiles") }
    }

    private func append(_ text: String) { console = String((console + text + "\n").suffix(50_000)) }
}
