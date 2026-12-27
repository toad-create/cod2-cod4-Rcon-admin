import Foundation
import Network

enum RconClient {
    static func command(profile: RconProfile, password: String, text: String) async throws -> String? {
        let host = profile.host.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !host.isEmpty, !host.contains("/"),
              !host.contains(where: \.isWhitespace),
              let port = NWEndpoint.Port(rawValue: profile.port), profile.port != 0 else {
            throw RconFailure.invalidHost
        }
        let packet = try RconProtocol.packet(password: password, command: text)
        let request = RconRequest(host: NWEndpoint.Host(host), port: port, packet: packet)
        return try await withTaskCancellationHandler(operation: {
            try await request.run()
        }, onCancel: { request.cancel() })
    }
}

/// All mutable request state is confined to the connection queue.
private final class RconRequest: @unchecked Sendable {
    private let queue = DispatchQueue(label: "hu.vtmk.codrcon.udp")
    private let connection: NWConnection
    private let packet: Data
    private var completion: CheckedContinuation<String?, Error>?
    private var finished = false
    private var sent = false
    private var parts: [String] = []
    private var bytes = 0
    private var idleTimeout: DispatchWorkItem?

    init(host: NWEndpoint.Host, port: NWEndpoint.Port, packet: Data) {
        connection = NWConnection(host: host, port: port, using: .udp)
        self.packet = packet
    }

    func run() async throws -> String? {
        try await withCheckedThrowingContinuation { continuation in
            queue.async { [self] in
                if finished {
                    continuation.resume(throwing: CancellationError())
                    return
                }
                completion = continuation
                connection.stateUpdateHandler = { [weak self] state in
                    guard let self else { return }
                    switch state {
                    case .ready: self.send()
                    case .failed(let error): self.finish(.failure(error))
                    case .cancelled: self.finish(.failure(CancellationError()))
                    default: break
                    }
                }
                connection.start(queue: queue)
                queue.asyncAfter(deadline: .now() + 4) { [weak self] in
                    guard let self else { return }
                    if self.sent { self.finish(.success(self.output)) }
                    else { self.finish(.failure(RconFailure.timeout)) }
                }
            }
        }
    }

    private var output: String? {
        parts.isEmpty ? nil : RconProtocol.clean(parts.joined())
    }

    private func send() {
        guard !sent else { return }
        sent = true
        connection.send(content: packet, completion: .contentProcessed { [weak self] error in
            guard let self else { return }
            if let error { self.finish(.failure(error)) }
            else { self.receive() }
        })
    }

    private func receive() {
        guard !finished else { return }
        connection.receiveMessage { [weak self] data, _, _, error in
            guard let self, !self.finished else { return }
            if let data, let text = RconProtocol.response(from: data) {
                self.parts.append(text)
                self.bytes += data.count
                if self.bytes >= 256_000 || self.parts.count >= 128 {
                    self.finish(.success(self.output))
                    return
                }
                self.idleTimeout?.cancel()
                let work = DispatchWorkItem { [weak self] in
                    guard let self else { return }
                    self.finish(.success(self.output))
                }
                self.idleTimeout = work
                self.queue.asyncAfter(deadline: .now() + 0.75, execute: work)
            }
            if let error {
                self.finish(self.parts.isEmpty ? .failure(error) : .success(self.output))
            } else {
                self.receive()
            }
        }
    }

    func cancel() {
        queue.async { [self] in finish(.failure(CancellationError())) }
    }

    private func finish(_ result: Result<String?, Error>) {
        guard !finished else { return }
        finished = true
        idleTimeout?.cancel()
        connection.stateUpdateHandler = nil
        connection.cancel()
        completion?.resume(with: result)
        completion = nil
    }
}
