# OpenAPI-first: die handgeschriebene Spec ist das Original

Der API-Vertrag zwischen Kotlin-Backend und React-Frontend steht in einer handgeschriebenen `openapi.yaml` im Repo, und diese Datei gilt als Original. Das Frontend nutzt einen daraus generierten TypeScript-Client. Das Backend wird von Hand gegen die Spec implementiert, und Contract-Tests in CI prüfen, dass es sie einhält. Wir haben uns dafür entschieden, weil der Eigentümer den API-Vertrag selbst vollständig beurteilen will: Jede Vertragsänderung soll als bewusster Diff in genau einer Datei erscheinen und nicht als Nebenprodukt von Kotlin-Annotationen.

## Considered Options

- **Code-first** (Spec aus Kotlin-Code und Annotationen erzeugt): bequemer, wurde verworfen. Der Vertrag würde sich unbemerkt mit dem Code ändern, und der Diff der erzeugten Spec ist schlecht reviewbar.

## Consequences

- Abgeleitete Werte (Laufzeitende, Kündigungsstichtag, Status, Monatskosten) sind in der Spec reine Ausgabefelder (`readOnly`). Der Client schickt sie nie.
- Für Kotlin wird kein Server-Code generiert. Die Kopplung an die Spec stellen allein die Contract-Tests her. Ohne sie gäbe es keine Garantie, dass das Backend die Spec einhält.
