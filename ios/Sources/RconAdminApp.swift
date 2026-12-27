import SwiftUI

@main
struct RconAdminApp: App {
    @StateObject private var admin = RconAdmin()

    var body: some Scene {
        WindowGroup {
            RconDashboard()
                .environmentObject(admin)
                .preferredColorScheme(.dark)
        }
    }
}

private struct RconDashboard: View {
    @EnvironmentObject private var admin: RconAdmin
    @State private var editing: RconProfile?
    @State private var deleteProfile: RconProfile?
    @State private var playerAction: PlayerAction?
    @State private var map = ""
    @State private var mode = ""
    @State private var command = ""

    private struct PlayerAction: Identifiable {
        var id: Int { player.id }
        let player: RconPlayer
        let ban: Bool
    }

    var body: some View {
        NavigationView {
            Form {
                servers
                if let profile = admin.selected {
                    match(profile)
                    playerSection
                    console
                }
            }
            .navigationTitle("CoD RCON")
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Menu {
                        Button("Magyar") { admin.language = "hu" }
                        Button("English") { admin.language = "en" }
                    } label: { Label(admin.language.uppercased(), systemImage: "globe") }
                }
            }
        }
        .navigationViewStyle(.stack)
        .tint(Color(red: 0.39, green: 0.76, blue: 1.0))
        .sheet(item: $editing) { ProfileSheet(profile: $0).environmentObject(admin) }
        .confirmationDialog(admin.t("Szerver törlése", "Delete server"), isPresented:
            Binding(get: { deleteProfile != nil }, set: { if !$0 { deleteProfile = nil } }),
            presenting: deleteProfile
        ) { profile in
            Button(admin.t("Törlés", "Delete"), role: .destructive) { admin.delete(profile) }
        } message: { profile in Text(profile.name) }
        .alert(item: $playerAction) { action in
            Alert(
                title: Text(action.ban ? admin.t("Játékos kitiltása", "Ban player") : admin.t("Játékos kirúgása", "Kick player")),
                message: Text("#\(action.player.slot)  \(action.player.name)"),
                primaryButton: .destructive(Text(action.ban ? "Ban" : "Kick")) {
                    admin.moderate(action.player, ban: action.ban)
                },
                secondaryButton: .cancel(Text(admin.t("Mégse", "Cancel")))
            )
        }
        .alert(
            admin.t("RCON hiba", "RCON error"),
            isPresented: Binding(get: { admin.error != nil }, set: { if !$0 { admin.error = nil } })
        ) {
            Button("OK") { admin.error = nil }
        } message: {
            Text(admin.error ?? "")
        }
        .onAppear(perform: syncSelection)
        .onChange(of: admin.selected) { _ in syncSelection() }
    }

    private var servers: some View {
        Section(admin.t("Szerverek", "Servers")) {
            if let profile = admin.selected {
                Picker(admin.t("Aktív szerver", "Active server"), selection:
                    Binding(get: { admin.selectedID }, set: { if let id = $0 { admin.select(id) } })
                ) {
                    ForEach(admin.profiles) { server in
                        Text("[\(server.game.rawValue)] \(server.name)").tag(Optional(server.id))
                    }
                }
                Text("\(profile.host) · UDP \(profile.port)")
                    .font(.subheadline.monospaced())
                    .foregroundColor(.secondary)
                Button { editing = profile } label: {
                    Label(admin.t("Profil szerkesztése", "Edit profile"), systemImage: "pencil")
                }
                Button(role: .destructive) { deleteProfile = profile } label: {
                    Label(admin.t("Profil törlése", "Delete profile"), systemImage: "trash")
                }
            }
            Button { editing = RconProfile() } label: {
                Label(admin.t("Új szerver", "Add server"), systemImage: "plus.circle")
            }
        }
        .disabled(admin.busy)
    }

    private func match(_ profile: RconProfile) -> some View {
        Section(admin.t("Pálya és játékmód", "Map and game mode")) {
            Picker(admin.t("Pálya", "Map"), selection: $map) {
                Text(admin.t("Válassz pályát", "Select map")).tag("")
                ForEach(profile.availableMaps, id: \.self) { code in
                    Text(mapNames[code].map { "\($0) · \(code)" } ?? code).tag(code)
                }
            }
            Picker(admin.t("Játékmód", "Game mode"), selection: $mode) {
                Text(admin.t("Válassz játékmódot", "Select game mode")).tag("")
                ForEach(profile.game.modes, id: \.self) { code in
                    Text("\(profile.game.modeLabel(code)) (\(code))").tag(code)
                }
            }
            Button { admin.launch(map: map, mode: mode) } label: {
                Label(admin.t("Pálya és mód indítása", "Start map and mode"), systemImage: "play.fill")
            }
            .disabled(map.isEmpty || mode.isEmpty)
            Button(admin.t("Csak pályát állít be", "Set map only")) { admin.command("map \(map)") }
                .disabled(map.isEmpty)
            Button(admin.t("Csak módot állít be", "Set mode only")) { admin.command("g_gametype \(mode)") }
                .disabled(mode.isEmpty)
            Button { admin.fetchMaps() } label: {
                Label(admin.t("Pályák beolvasása", "Fetch server maps"), systemImage: "arrow.down.circle")
            }
            Menu {
                Button("map_rotate") { admin.command("map_rotate") }
                Button("fast_restart") { admin.command("fast_restart") }
                Button("map_restart") { admin.command("map_restart") }
            } label: {
                Label(admin.t("Pályaváltás és újraindítás", "Rotate and restart"), systemImage: "arrow.clockwise")
            }
        }
        .disabled(admin.busy)
    }

    private var playerSection: some View {
        Section(admin.t("Játékosok", "Players")) {
            Button { admin.status() } label: {
                Label(admin.t("Állapot és játékoslista", "Status and players"), systemImage: "person.2")
            }
            if admin.hasStatus && admin.players.isEmpty {
                Text(admin.t("A válaszban nincs játékos.", "The response contains no players."))
                    .foregroundColor(.secondary)
            }
            ForEach(admin.players) { player in
                VStack(alignment: .leading, spacing: 7) {
                    Text("#\(player.slot)  \(player.name)").font(.headline)
                    Text("\(admin.t("Pont", "Score")) \(player.score)  ·  Ping \(player.ping)")
                        .font(.caption.monospaced()).foregroundColor(.secondary)
                    HStack(spacing: 18) {
                        Button("Kick") { playerAction = PlayerAction(player: player, ban: false) }
                        Button("Ban", role: .destructive) { playerAction = PlayerAction(player: player, ban: true) }
                    }
                    .buttonStyle(.borderless)
                }
            }
        }
        .disabled(admin.busy)
    }

    private var console: some View {
        Section(admin.t("RCON-konzol", "RCON console")) {
            TextField(admin.t("Parancs", "Command"), text: $command)
                .textInputAutocapitalization(.never).disableAutocorrection(true)
                .font(.body.monospaced())
                .onSubmit(sendCommand)
                .disabled(admin.busy)
            Button { sendCommand() } label: {
                Label(admin.t("Küldés", "Send"), systemImage: "paperplane")
            }
            .disabled(admin.busy || command.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            if admin.busy {
                ProgressView(admin.t("Válaszra vár…", "Waiting for a response…"))
            }
            if !admin.console.isEmpty {
                ScrollView {
                    Text(admin.console)
                        .font(.footnote.monospaced())
                        .textSelection(.enabled)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
                .frame(maxHeight: 240)
                Button(admin.t("Konzol törlése", "Clear console")) { admin.clearConsole() }
                    .disabled(admin.busy)
            }
        }
    }

    private func sendCommand() {
        let text = command.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty, !admin.busy else { return }
        command = ""
        admin.command(text)
    }

    private func syncSelection() {
        guard let profile = admin.selected else {
            map = ""; mode = ""
            return
        }
        if !profile.availableMaps.contains(map) { map = profile.availableMaps.first ?? "" }
        if !profile.game.modes.contains(mode) { mode = profile.game.modes.first ?? "" }
    }
}

private struct ProfileSheet: View {
    @EnvironmentObject private var admin: RconAdmin
    @Environment(\.dismiss) private var dismiss
    @State private var profile: RconProfile
    @State private var port: String
    @State private var password = ""
    @State private var error: String?
    @State private var savedPasswordLoaded = false

    init(profile: RconProfile) {
        _profile = State(initialValue: profile)
        _port = State(initialValue: String(profile.port))
    }

    var body: some View {
        NavigationView {
            Form {
                Section(admin.t("Szerverprofil", "Server profile")) {
                    TextField(admin.t("Név", "Name"), text: $profile.name)
                    Picker(admin.t("Játék", "Game"), selection: $profile.game) {
                        ForEach(RconGame.allCases) { game in Text(game.rawValue).tag(game) }
                    }
                    TextField(admin.t("IP-cím vagy gépnév", "IP or hostname"), text: $profile.host)
                        .keyboardType(.URL).textInputAutocapitalization(.never).disableAutocorrection(true)
                    TextField("UDP port", text: $port).keyboardType(.numberPad)
                    SecureField(admin.t("RCON-jelszó", "RCON password"), text: $password)
                        .textInputAutocapitalization(.never).disableAutocorrection(true)
                }
                if let error { Text(error).foregroundColor(.red) }
            }
            .navigationTitle(admin.t("Szerverprofil", "Server profile"))
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(admin.t("Mégse", "Cancel")) { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(admin.t("Mentés", "Save"), action: save)
                        .disabled(!savedPasswordLoaded)
                }
            }
        }
        .navigationViewStyle(.stack)
        .onAppear {
            guard !savedPasswordLoaded else { return }
            do {
                password = try admin.password(for: profile)
                savedPasswordLoaded = true
            } catch { self.error = admin.message(error) }
        }
    }

    private func save() {
        guard let port = UInt16(port), port > 0 else {
            error = admin.t("A UDP-port 1 és 65535 közötti szám legyen.", "Use a UDP port from 1 to 65535.")
            return
        }
        let address = profile.host.trimmingCharacters(in: .whitespacesAndNewlines)
        let name = profile.name.trimmingCharacters(in: .whitespacesAndNewlines)
        var updated = profile
        updated.host = address
        updated.port = port
        updated.name = name.isEmpty ? address : name
        if let old = admin.profiles.first(where: { $0.id == updated.id }),
           old.game != updated.game || old.host != updated.host || old.port != updated.port {
            updated.maps = []
        }
        do {
            try admin.save(updated, password: password)
            dismiss()
        } catch { self.error = admin.message(error) }
    }
}

private let mapNames = [
    "mp_toujane": "Toujane", "mp_carentan": "Carentan", "mp_burgundy": "Burgundy",
    "mp_matmata": "Matmata", "mp_dawnville": "Dawnville", "mp_trainstation": "Trainstation",
    "mp_breakout": "Villers-Bocage", "mp_decoy": "El Alamein", "mp_farmhouse": "Beltot",
    "mp_railyard": "Stalingrad Railyard", "mp_rhine": "Wallendar", "mp_crash": "Crash",
    "mp_crash_snow": "Winter Crash", "mp_strike": "Strike", "mp_backlot": "Backlot",
    "mp_crossfire": "Crossfire", "mp_vacant": "Vacant", "mp_shipment": "Shipment",
    "mp_overgrown": "Overgrown", "mp_citystreets": "District", "mp_cargoship": "Wet Work",
    "mp_convoy": "Ambush", "mp_farm": "Downpour", "mp_valley_summer": "Valley Summer",
]
