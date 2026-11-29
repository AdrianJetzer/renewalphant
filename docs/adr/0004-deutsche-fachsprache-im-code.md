# Deutsche Fachsprache im Code und in der API

Fachbegriffe stehen im Code, in der OpenAPI-Spec und in der Datenbank auf Deutsch und genau so, wie das `GLOSSARY.md` sie definiert, z. B. `Vertrag`, `Laufzeitmodell`, `Kuendigungsstichtag` oder `GET /vertraege`. Technische Begriffe wie `Repository`, `Route` oder `Migration` bleiben englisch. So gibt es zwischen dem Glossar, dem API-Vertrag und dem Code keine Übersetzungsschicht. Der Eigentümer will Backend und API-Vertrag selbst vollständig beurteilen, und das geht am besten, wenn ein Begriff überall gleich heißt.

## Consequences

- Umlaute werden in Bezeichnern ersetzt (ä → ae, ö → oe, ü → ue, ß → ss), z. B. `kuendigungsfrist`. In Texten der Oberfläche bleiben sie erhalten.
- Neue Fachbegriffe kommen zuerst ins Glossar und erst danach in den Code.
