import SwiftUI

struct ContentView: View {
    @StateObject private var ble = ScufBle()

    var body: some View {
        NavigationView {
            List {
                Section(header: Text("État")) {
                    Text(ble.etat)
                    if let b = ble.batterie { Text("Batterie : \(b) %") }
                    if let p = ble.profil { Text("Profil actif : \(p + 1)") }
                }
                Section(header: Text("Manette")) {
                    Button("Chercher la manette") { ble.chercher() }
                    ForEach(ble.trouves) { t in
                        Button("\(t.nom)  (\(t.rssi) dBm)") { ble.connecter(t) }
                    }
                    if ble.prete {
                        Button("Lire la configuration") { ble.lireConfiguration() }
                        Button("Déconnecter") { ble.deconnecter() }
                    }
                }
                if !ble.tableRemap.isEmpty {
                    Section(header: Text("Table des touches (brute)")) {
                        Text(ble.tableRemap).font(.system(.footnote, design: .monospaced))
                    }
                }
                Section(header: Text("Journal")) {
                    Text(ble.journal.suffix(60).joined(separator: "\n"))
                        .font(.system(.caption2, design: .monospaced))
                }
            }
            .navigationTitle("Manette Config")
        }
        .navigationViewStyle(StackNavigationViewStyle())
    }
}
