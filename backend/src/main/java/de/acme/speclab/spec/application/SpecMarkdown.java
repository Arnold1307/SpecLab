package de.acme.speclab.spec.application;

/** Rendert eine Spec-Version als Markdown, damit sie als Wissensquelle lesbar ist. */
public final class SpecMarkdown {

    private SpecMarkdown() {}

    public static String render(SpecView s) {
        StringBuilder b = new StringBuilder();
        b.append("# ").append(s.workItemKey()).append(" – Spec v").append(s.versionNo()).append("\n\n");
        b.append("## Warum\n").append(nz(s.why())).append("\n\n");
        b.append("## Was ändert sich\n").append(nz(s.what())).append("\n\n");
        b.append("## Anforderungen\n");
        for (SpecView.RequirementView r : s.requirements()) {
            b.append("\n### ").append(r.title()).append("\n").append(nz(r.text())).append("\n");
            for (SpecView.ScenarioView sc : r.scenarios()) {
                b.append("\n- Szenario ").append(sc.title())
                        .append(": gegeben ").append(nz(sc.given()))
                        .append(", wenn ").append(nz(sc.when()))
                        .append(", dann ").append(nz(sc.then())).append("\n");
            }
            if (!r.sources().isEmpty()) {
                b.append("\nQuellen: ").append(String.join(", ", r.sources())).append("\n");
            }
        }
        if (s.designMd() != null && !s.designMd().isBlank()) {
            b.append("\n## Ansatz\n").append(s.designMd()).append("\n");
        }
        if (!s.assumptions().isEmpty()) {
            b.append("\n## Annahmen\n");
            s.assumptions().forEach(a -> b.append("- ").append(a).append("\n"));
        }
        return b.toString();
    }

    private static String nz(String v) {
        return v == null ? "" : v;
    }
}
