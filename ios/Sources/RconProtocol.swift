import Foundation

enum RconGame: String, Codable, CaseIterable, Identifiable {
    case cod2 = "CoD 2"
    case cod4 = "CoD 4"
    var id: String { rawValue }

    var maps: [String] {
        switch self {
        case .cod2:
            return ["mp_brecourt", "mp_burgundy", "mp_carentan", "mp_dawnville", "mp_decoy",
                    "mp_downtown", "mp_farmhouse", "mp_harbor", "mp_leningrad", "mp_matmata",
                    "mp_railyard", "mp_rhine", "mp_toujane", "mp_trainstation", "mp_breakout"]
        case .cod4:
            return ["mp_bloc", "mp_bog", "mp_broadcast", "mp_backlot", "mp_cargoship",
                    "mp_citystreets", "mp_convoy", "mp_countdown", "mp_crash", "mp_crash_snow",
                    "mp_creek", "mp_crossfire", "mp_farm", "mp_killhouse", "mp_overgrown",
                    "mp_pipeline", "mp_shipment", "mp_showdown", "mp_strike", "mp_vacant"]
        }
    }

    var modes: [String] {
        switch self {
        case .cod2: return ["sd", "tdm", "dm", "ctf", "hq"]
        case .cod4: return ["sd", "tdm", "dm", "dom", "koth", "sab", "war"]
        }
    }

    func modeLabel(_ mode: String) -> String {
        switch mode {
        case "sd": return "Search & Destroy"
        case "tdm", "war": return "Team Deathmatch"
        case "dm": return "Free-for-All"
        case "ctf": return "Capture the Flag"
        case "dom": return "Domination"
        case "hq", "koth": return "Headquarters"
        case "sab": return "Sabotage"
        default: return mode
        }
    }
}

struct RconProfile: Codable, Identifiable, Equatable {
    var id = UUID()
    var name = ""
    var host = ""
    var port: UInt16 = 28960
    var game: RconGame = .cod2
    var maps: [String] = []

    var availableMaps: [String] { maps.isEmpty ? game.maps : maps }
}

struct RconPlayer: Identifiable, Equatable {
    let slot: Int
    let name: String
    let score: Int
    let ping: String
    var id: Int { slot }
}

enum RconFailure: Error {
    case invalidHost
    case invalidPassword
    case invalidCommand
    case timeout
    case storage(Int32)
    case server(String)
}

enum RconProtocol {
    private static let header = Data([255, 255, 255, 255])
    private static let printHeader = header + Data("print".utf8)
    private static let colors = try! NSRegularExpression(pattern: #"\^[0-9]"#)
    private static let rotationMap = try! NSRegularExpression(pattern: #"(?i)\bmap\s+["']?([a-z0-9_-]+)\b"#)
    private static let mapFile = try! NSRegularExpression(pattern: #"(?i)(?:^|[/\s])([a-z0-9_-]+)\.d3dbsp\b"#)
    private static let mapToken = try! NSRegularExpression(pattern: #"(?i)\bmp_[a-z0-9_-]+\b"#)
    private static let playerRow = try! NSRegularExpression(
        pattern: #"^\s*(\d+)\s+(-?\d+)\s+(\d+|CNCT|ZMBI)\s+(.+?)\s+\d+\s+\S+\s+\d+\s+\d+\s*$"#,
        options: .caseInsensitive
    )

    static func packet(password: String, command: String) throws -> Data {
        guard !password.isEmpty,
              password.unicodeScalars.allSatisfy({ !CharacterSet.whitespacesAndNewlines.contains($0)
                && !CharacterSet.controlCharacters.contains($0) && $0 != "\"" }),
              password.data(using: .isoLatin1) != nil else { throw RconFailure.invalidPassword }
        guard !command.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              !command.unicodeScalars.contains(where: CharacterSet.controlCharacters.contains),
              let body = "rcon \(password) \(command)".data(using: .isoLatin1),
              body.count + header.count <= 4096 else { throw RconFailure.invalidCommand }
        return header + body
    }

    static func response(from packet: Data) -> String? {
        guard packet.starts(with: printHeader) else { return nil }
        var body = packet.dropFirst(printHeader.count)
        if body.first == 10 { body = body.dropFirst() }
        while body.last == 0 { body = body.dropLast() }
        return String(data: Data(body), encoding: .utf8) ?? String(data: Data(body), encoding: .isoLatin1)
    }

    static func clean(_ string: String) -> String {
        colors.stringByReplacingMatches(in: string, range: NSRange(string.startIndex..., in: string), withTemplate: "")
    }

    static func authError(_ response: String) -> Bool {
        let response = response.lowercased()
        return response.contains("bad rconpassword") || response.contains("invalid rcon password") ||
            response.contains("invalid password") || response.contains("rconpassword is not set")
    }

    static func maps(in rotation: String, directory: String) -> [String] {
        var seen = Set<String>()
        func names(_ regex: NSRegularExpression, in text: String, group: Int) -> [String] {
            regex.matches(in: text, range: NSRange(text.startIndex..., in: text)).compactMap { match in
                guard let range = Range(match.range(at: group), in: text) else { return nil }
                return String(text[range]).lowercased()
            }
        }
        let candidates = names(rotationMap, in: rotation, group: 1) +
            names(mapFile, in: directory, group: 1) +
            names(mapToken, in: directory, group: 0)
        return candidates.filter { seen.insert($0).inserted }
    }

    static func players(in status: String) -> [RconPlayer] {
        var hasGuid = false
        var results: [RconPlayer] = []
        for raw in clean(status).split(whereSeparator: \.isNewline) {
            let line = String(raw)
            let fields = line.lowercased().split(whereSeparator: \.isWhitespace)
            if fields.first == "num", fields.contains("name") {
                hasGuid = fields.contains("guid") || fields.contains("steamid")
                continue
            }
            guard let match = playerRow.firstMatch(in: line, range: NSRange(line.startIndex..., in: line)),
                  let slotRange = Range(match.range(at: 1), in: line), let slot = Int(line[slotRange]),
                  let scoreRange = Range(match.range(at: 2), in: line), let score = Int(line[scoreRange]),
                  let pingRange = Range(match.range(at: 3), in: line),
                  let nameRange = Range(match.range(at: 4), in: line) else { continue }
            let nameAndGuid = line[nameRange]
            let name = hasGuid ? nameAndGuid.split(maxSplits: 1, whereSeparator: \.isWhitespace).dropFirst().first : nameAndGuid
            results.append(RconPlayer(slot: slot, name: name.map { String($0) } ?? "#\(slot)", score: score, ping: String(line[pingRange])))
        }
        return results
    }
}
