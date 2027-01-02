# Vendored Maven-Artefakte

Enthält fertige Artefakte, die **nicht** öffentlich verfügbar sind, sondern aus
privaten Quell-Repos stammen. `backend/pom.xml` bindet dieses Verzeichnis als
Maven-Repository ein (`${project.baseUri}libs/maven-repo`, Repository-ID
`speclab-vendored`), deshalb brauchen lokale Builds, CI und frische Klone
**keinerlei Zugangsdaten**.

## Inhalt

| Artefakt | Version | Quelle | SHA-256 (Jar) |
| --- | --- | --- | --- |
| `de.sdlc:sdlc-contracts` | 2.2.0 | Tag `v2.2.0` in `Arnold1307/sdlc-contracts` | `5dc09df5b3e2eac5ba53e1d726e1ad0962e6a7421d8fcf79a39d983929adddaa` |

Errichtet aus dem Tag `v2.2.0` durch `mvn -f java/pom.xml package -DskipTests`;
übernommen sind Jar, Pom und die dazugehörigen `.sha1`-Prüfsummen. Die SHA-256
ist eine Momentaufnahme: Jar-Dateien sind nicht byte-reproduzierbar
(Eintrag-Zeitstempel im Zip), ein erneutes Bauen des Tags liefert einen anderen
Hash. Verlässlich gepinnt ist der **Tag**; die `.sha1`-Dateien gehören zu den
Dateien hier und werden von der CI gegen sie geprüft.

## Nach einem Versionswechsel neu einspielen

```powershell
.\scripts\vendor-contracts.ps1 -Version 2.2.0
```

Für einen bereits lokal vorhandenen Checkout von `sdlc-contracts`:

```powershell
.\scripts\vendor-contracts.ps1 -Version 2.2.0 -SourceDir C:\Develop\SDLC\sdlc-contracts
```

Das Skript holt den Tag `v<Version>`, baut das Artefakt, legt Jar und Pom hier ab,
schreibt die `.sha1`-Dateien und entfernt alte Versionen. Danach in `backend/pom.xml`
die Version anheben und `CHANGELOG.md` pflegen.

Die CI prüft in den Jobs `backend` und `maven-security`, ob das gepinnte Artefakt
hier vollständig und unverändert liegt (`.github/scripts/check-contracts-vendored.sh`).

## Mitgelieferte Bibliothek: Rulewright

[`maven-repo/`](maven-repo/) enthält Rulewright 0.5.0 (`rulewright-annotations`, `rulewright-starter`, `rulewright-test`).
Rulewright ist noch in keinem Maven-Repository veröffentlicht. Durch die Kopie laufen lokaler Build, CI und
Docker-Build ohne weitere Einrichtung. In das ausgelieferte Programm gelangt nur `rulewright-annotations`.

Neue Version übernehmen: in Rulewright `mvn clean install` ausführen, `.pom` und `.jar` der vier Artefakte
(`rulewright`, `-annotations`, `-starter`, `-test`) aus `~/.m2/repository/io/github/arnold1307/` hierher kopieren,
je Datei eine `.sha1`-Datei ergänzen und `rulewright.version` in der [`pom.xml`](../pom.xml) anpassen.
Sobald Rulewright veröffentlicht ist, entfallen dieser Ordner und der `<repository>`-Eintrag.
