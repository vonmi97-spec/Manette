import Foundation
import CoreBluetooth

struct TrouvePeriph: Identifiable {
    let id: UUID
    let nom: String
    let rssi: Int
    let peripheral: CBPeripheral
}

/// Connexion Bluetooth à la manette et dialogue avec son service de configuration.
final class ScufBle: NSObject, ObservableObject, CBCentralManagerDelegate, CBPeripheralDelegate {
    @Published var etat = "Bluetooth en préparation…"
    @Published var trouves: [TrouvePeriph] = []
    @Published var journal: [String] = []
    @Published var prete = false
    @Published var batterie: Int? = nil
    @Published var profil: Int? = nil
    @Published var tableRemap = ""

    private var central: CBCentralManager!
    private var periph: CBPeripheral?
    private var ecriture: CBCharacteristic?
    private var notif: CBCharacteristic?
    private var file: [[UInt8]] = []
    private var occupe = false
    private var tampon: [UInt8] = []

    private static let standards: Set<String> = ["1800", "1801", "180A", "180F", "1812", "1813"]

    override init() {
        super.init()
        central = CBCentralManager(delegate: self, queue: .main)
    }

    private func log(_ s: String) {
        journal.append(s)
        if journal.count > 400 { journal.removeFirst(100) }
    }

    // MARK: Recherche et connexion

    func chercher() {
        guard central.state == .poweredOn else { etat = "Bluetooth indisponible : active-le dans les réglages"; return }
        trouves = []
        etat = "Recherche de la manette…"
        central.scanForPeripherals(withServices: nil, options: [CBCentralManagerScanOptionAllowDuplicatesKey: false])
        DispatchQueue.main.asyncAfter(deadline: .now() + 12) { [weak self] in
            guard let self = self else { return }
            if self.periph == nil { self.central.stopScan(); self.etat = "Recherche terminée" }
        }
    }

    func connecter(_ p: TrouvePeriph) {
        central.stopScan()
        deconnecter()
        periph = p.peripheral
        p.peripheral.delegate = self
        etat = "Connexion à \(p.nom)…"
        central.connect(p.peripheral, options: nil)
    }

    func deconnecter() {
        prete = false
        file.removeAll(); occupe = false; tampon.removeAll()
        if let p = periph { central.cancelPeripheralConnection(p) }
        periph = nil; ecriture = nil; notif = nil
    }

    func centralManagerDidUpdateState(_ c: CBCentralManager) {
        switch c.state {
        case .poweredOn: etat = "Prête à chercher la manette"
        case .unauthorized: etat = "Autorise le Bluetooth pour Manette Config dans Réglages"
        case .poweredOff: etat = "Bluetooth éteint"
        default: etat = "Bluetooth indisponible"
        }
    }

    func centralManager(_ c: CBCentralManager, didDiscover p: CBPeripheral, advertisementData: [String: Any], rssi RSSI: NSNumber) {
        let nom = p.name ?? (advertisementData[CBAdvertisementDataLocalNameKey] as? String) ?? ""
        let maj = nom.uppercased()
        guard maj.contains("SCUF") || maj.contains("OMEGA") || maj.contains("CORSAIR") else { return }
        if !trouves.contains(where: { $0.id == p.identifier }) {
            trouves.append(TrouvePeriph(id: p.identifier, nom: nom, rssi: RSSI.intValue, peripheral: p))
        }
    }

    func centralManager(_ c: CBCentralManager, didConnect p: CBPeripheral) {
        etat = "Connectée, recherche du service de configuration…"
        p.discoverServices(nil)
    }

    func centralManager(_ c: CBCentralManager, didFailToConnect p: CBPeripheral, error: Error?) {
        etat = "Connexion impossible : \(error?.localizedDescription ?? "erreur inconnue")"
    }

    func centralManager(_ c: CBCentralManager, didDisconnectPeripheral p: CBPeripheral, error: Error?) {
        prete = false
        etat = "Déconnectée\(error.map { " (\($0.localizedDescription))" } ?? "")"
    }

    // MARK: Services

    func peripheral(_ p: CBPeripheral, didDiscoverServices error: Error?) {
        for s in p.services ?? [] {
            log("Service \(s.uuid.uuidString)")
            if Self.standards.contains(s.uuid.uuidString.uppercased()) { continue }
            p.discoverCharacteristics(nil, for: s)
        }
    }

    func peripheral(_ p: CBPeripheral, didDiscoverCharacteristicsFor s: CBService, error: Error?) {
        guard notif == nil else { return }
        let cars = s.characteristics ?? []
        for c in cars { log("   car. \(c.uuid.uuidString) props=0x\(String(c.properties.rawValue, radix: 16))") }
        let n = cars.first { $0.properties.contains(.notify) }
        let w = cars.first { $0 !== n && ($0.properties.contains(.write) || $0.properties.contains(.writeWithoutResponse)) }
        if let n = n, let w = w {
            notif = n; ecriture = w
            log("Canal : notif \(n.uuid.uuidString) / écriture \(w.uuid.uuidString)")
            p.setNotifyValue(true, for: n)
        }
    }

    func peripheral(_ p: CBPeripheral, didUpdateNotificationStateFor c: CBCharacteristic, error: Error?) {
        if let e = error { etat = "Notification impossible : \(e.localizedDescription)"; return }
        prete = true
        etat = "Prête ✔"
        envoyer(ScufProtocol.handshake())
        envoyer(ScufProtocol.read(ScufProtocol.battery))
        envoyer(ScufProtocol.read(ScufProtocol.deviceInfo))
        envoyer(ScufProtocol.read(ScufProtocol.activeProfile))
    }

    // MARK: Envoi / réception

    func envoyer(_ trame: [UInt8]) {
        file.append(trame)
        pomper()
    }

    private func pomper() {
        guard !occupe, let p = periph, let c = ecriture, !file.isEmpty else { return }
        let t = file.removeFirst()
        occupe = true
        if let d = ScufProtocol.parse(t) { log("→ " + ScufProtocol.hex(d.payload)) }
        let type: CBCharacteristicWriteType = c.properties.contains(.write) ? .withResponse : .withoutResponse
        p.writeValue(Data(t), for: c, type: type)
        if type == .withoutResponse {
            occupe = false
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) { [weak self] in self?.pomper() }
        }
    }

    func peripheral(_ p: CBPeripheral, didWriteValueFor c: CBCharacteristic, error: Error?) {
        if let e = error { log("Échec d'envoi : \(e.localizedDescription)") }
        occupe = false
        pomper()
    }

    func peripheral(_ p: CBPeripheral, didUpdateValueFor c: CBCharacteristic, error: Error?) {
        guard let v = c.value else { return }
        for b in v {
            tampon.append(b)
            if b == 0 && tampon.count >= 5 {
                let raw = tampon; tampon.removeAll()
                guard let r = ScufProtocol.parse(raw) else { log("← trame illisible"); continue }
                if r.header[1] == 0x13 { continue }   // flux en direct, ignoré
                log("← " + ScufProtocol.hex(r.payload))
                traiter(r.payload)
            } else if b == 0 {
                tampon.removeAll()
            }
        }
    }

    private func traiter(_ p: [UInt8]) {
        guard let code = p.first else { return }
        switch Int(code) {
        case ScufProtocol.battery:
            if p.count > 3 { batterie = Int(p[3]); etat = "Prête ✔ — batterie \(Int(p[3])) %" }
        case ScufProtocol.activeProfile:
            if p.count > 3 { profil = min(Int(p[3]), 2) }
        case ScufProtocol.readRemapCode:
            tableRemap = ScufProtocol.hex(p)
        default: break
        }
    }

    func lireConfiguration() {
        guard prete else { return }
        let pr = profil ?? 0
        envoyer(ScufProtocol.read(ScufProtocol.readSocd))
        envoyer(ScufProtocol.read(ScufProtocol.readPolling))
        envoyer(ScufProtocol.readRemap(profile: pr))
        for side in 0...1 {
            for c in ScufProtocol.sideReads { envoyer(ScufProtocol.read(c, [pr, side])) }
        }
    }
}
