import Foundation

@main
struct RconSmokeTest {
    static func main() async throws {
        let packet = try RconProtocol.packet(password: "fixture", command: "status")
        precondition(packet == Data([255, 255, 255, 255]) + Data("rcon fixture status".utf8))
        do {
            _ = try RconProtocol.packet(password: "fixture", command: "status\nmap mp_crash")
            preconditionFailure("Accepted a command containing a newline")
        } catch RconFailure.invalidCommand {}

        let maps = RconProtocol.maps(
            in: "gametype tdm map mp_toujane map vtmktoujane map mp_toujane",
            directory: "maps/mp/MP_VALLEY_SUMMER.d3dbsp\nmaps/mp/market_night.d3dbsp\nmp_crash"
        )
        precondition(maps == ["mp_toujane", "vtmktoujane", "mp_valley_summer", "market_night", "mp_crash"])
        let withoutGuid = "num score ping name lastmsg address qport rate\n1 -3 42 ^1Two Words 0 127.0.0.1:28960 123 25000"
        precondition(RconProtocol.players(in: withoutGuid).first?.name == "Two Words")

        guard CommandLine.arguments.count == 2, let port = UInt16(CommandLine.arguments[1]) else {
            preconditionFailure("Expected a UDP fixture port")
        }
        let profile = RconProfile(name: "Fixture", host: "127.0.0.1", port: port)
        let reply = try await RconClient.command(profile: profile, password: "fixture", text: "status")
        precondition(reply?.contains("mp_toujane") == true)
        precondition(RconProtocol.players(in: reply ?? "") == [
            RconPlayer(slot: 4, name: "First Player", score: -2, ping: "35"),
            RconPlayer(slot: 7, name: "Joining Player", score: 0, ping: "CNCT"),
        ])
        print("PASS RCON packet, multi-datagram UDP response, CoD status and custom maps")
    }
}
