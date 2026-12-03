import Foundation

/// Protocole de configuration SCUF Omega (même format que l'appli Android).
/// Trame = [en-tête 2 octets] + COBS(charge utile + CRC16) + 0x00
enum ScufProtocol {
    static let hdrHandshake: [UInt8] = [0x84, 0x01]
    static let hdrCmd: [UInt8] = [0x84, 0x11]

    static let keepalive = 0x02
    static let activeProfile = 0x0D
    static let battery = 0x1D
    static let readRemapCode = 0x19
    static let deviceInfo = 0x0B
    static let readPolling = 0x20
    static let readSocd = 0x56
    static let sideReads = [0x63, 0x65, 0x11, 0x13, 0x15, 0x17]

    static func crc16(_ data: [UInt8]) -> UInt16 {
        var c: UInt16 = 0xFFFF
        for b in data {
            c ^= UInt16(b) << 8
            for _ in 0..<8 {
                c = (c & 0x8000) != 0 ? ((c << 1) ^ 0x1021) : (c << 1)
            }
        }
        return c
    }

    static func cobsEncode(_ data: [UInt8]) -> [UInt8] {
        var out: [UInt8] = [0]
        var codeIdx = 0
        var code: UInt8 = 1
        for b in data {
            if b == 0 {
                out[codeIdx] = code
                codeIdx = out.count
                out.append(0)
                code = 1
            } else {
                out.append(b)
                code += 1
                if code == 0xFF {
                    out[codeIdx] = code
                    codeIdx = out.count
                    out.append(0)
                    code = 1
                }
            }
        }
        out[codeIdx] = code
        return out
    }

    static func cobsDecode(_ b: [UInt8]) -> [UInt8] {
        var out: [UInt8] = []
        var i = 0
        while i < b.count {
            let c = Int(b[i])
            if c == 0 { break }
            let end = min(i + c, b.count)
            if i + 1 < end { out.append(contentsOf: b[(i + 1)..<end]) }
            i += c
            if c < 0xFF && i < b.count && b[i] != 0 { out.append(0) }
        }
        return out
    }

    static func frame(_ header: [UInt8], _ payload: [UInt8]) -> [UInt8] {
        let c = crc16(header + payload)
        let body = payload + [UInt8(c & 0xFF), UInt8(c >> 8)]
        return header + cobsEncode(body) + [0]
    }

    /// Retourne (en-tête, charge utile) si la trame est valide.
    static func parse(_ raw: [UInt8]) -> (header: [UInt8], payload: [UInt8])? {
        if raw.count < 5 { return nil }
        let header = Array(raw[0..<2])
        let dec = cobsDecode(Array(raw[2...]))
        if dec.count < 2 { return nil }
        let payload = Array(dec[0..<(dec.count - 2)])
        let crc = UInt16(dec[dec.count - 2]) | (UInt16(dec[dec.count - 1]) << 8)
        if crc16(header + payload) != crc { return nil }
        return (header, payload)
    }

    static func cmd(_ code: Int, _ args: [Int] = []) -> [UInt8] {
        [UInt8(code), 0] + args.map { UInt8(truncatingIfNeeded: $0) }
    }

    static func read(_ code: Int, _ args: [Int] = []) -> [UInt8] {
        frame(hdrCmd, cmd(code, args))
    }

    static func handshake() -> [UInt8] {
        var rnd: [UInt8] = []
        for _ in 0..<4 { rnd.append(UInt8.random(in: 0...255)) }
        return frame(hdrHandshake, [0, 0] + rnd)
    }

    static func readRemap(profile: Int) -> [UInt8] {
        frame(hdrCmd, cmd(readRemapCode, [profile, 0]))
    }

    static func hex(_ b: [UInt8]) -> String {
        b.map { String(format: "%02x", $0) }.joined(separator: " ")
    }
}
