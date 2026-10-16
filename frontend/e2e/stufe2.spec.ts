import { test, expect, type Page } from "@playwright/test";
import AxeBuilder from "@axe-core/playwright";

async function a11y(page: Page, where: string) {
  const result = await new AxeBuilder({ page })
    .withTags(["wcag2a", "wcag2aa", "wcag21aa", "wcag22aa"])
    .analyze();
  const serious = result.violations.filter(
    (v) => v.impact === "serious" || v.impact === "critical",
  );
  expect(
    serious,
    `${where}: ${serious.map((v) => v.id).join(", ")}`,
  ).toEqual([]);
}

async function asPersona(page: Page, label: string) {
  await page.getByLabel("Person wechseln").click();
  await page.getByRole("option", { name: label }).click();
}

test("Stufe 2: Freigabe → Abnahme → Release – vollständiger Workflow", async ({
  page,
  request,
}) => {
  // Start with a submitted spec ready for approval
  await request.post("/api/demo/reset", { headers: { "X-Persona": "lena" } });

  // Navigate to a work item that needs approval (PROJ-348 from demo)
  await page.goto("/items/PROJ-348");
  await asPersona(page, "Lena · RE");
  await expect(page.getByRole("heading", { level: 1 })).toContainText("PROJ-348");
  await a11y(page, "Work Item Overview");

  // === Gate 1: Approval ===
  await page.getByRole("button", { name: /Freigabe/ }).click();
  await expect(page).toHaveURL(/\/items\/PROJ-348\/freigabe$/);
  await a11y(page, "Freigabe (Approval)");

  // RE (Lena) approves
  await expect(
    page.getByRole("region", { name: "Freigabe" }),
  ).toContainText("Lena");
  await page.getByRole("button", { name: "Freigeben" }).click();
  await expect(
    page.getByRole("region", { name: "Freigabe" }),
  ).toContainText("RE: Lena hat freigegeben");

  // Dev (Tom) approves
  await asPersona(page, "Tom · Dev");
  await page.getByRole("button", { name: "Freigeben" }).click();
  await expect(
    page.getByRole("status").filter({ hasText: "Freigegeben." }),
  ).toBeVisible();
  await a11y(page, "After Approval");

  // === Gate 2: Acceptance Testing ===
  await page.getByRole("button", { name: /Abnahme/ }).click();
  await expect(page).toHaveURL(/\/items\/PROJ-348\/abnahme$/);
  await a11y(page, "Abnahme (Acceptance)");

  // QA (Sarah) runs acceptance test - pass scenario
  await asPersona(page, "Sarah · QA");
  await expect(page.getByRole("heading", { level: 2 })).toContainText(
    "Test durchführen",
  );

  // Mark as passed
  await page.getByRole("button", { name: "Erfolgreich" }).click();
  await expect(page.getByRole("status")).toContainText("Abgenommen");
  await a11y(page, "After Acceptance Pass");

  // === Gate 3: Release Simulation ===
  await page.getByRole("button", { name: /Freigabe zu Production/ }).click();
  await expect(page).toHaveURL(/\/items\/PROJ-348\/release$/);
  await a11y(page, "Release");

  // Check alpha phase
  await expect(page.getByRole("heading", { level: 2 })).toContainText("Alpha");
  await expect(page.getByText(/Aktualisiert/)).toBeVisible();
  await page.getByRole("button", { name: /Alpha starten/ }).click();
  await expect(
    page.getByRole("region", { name: "Release Simulation" }),
  ).toContainText("Alpha läuft");
  await a11y(page, "Release Alpha Phase");

  // Proceed to beta
  await page.getByRole("button", { name: /Beta starten/ }).click();
  await expect(
    page.getByRole("region", { name: "Release Simulation" }),
  ).toContainText("Beta läuft");
  await a11y(page, "Release Beta Phase");

  // Complete with production release
  await page.getByRole("button", { name: /Production starten/ }).click();
  await expect(
    page.getByRole("status").filter({ hasText: /Production/ }),
  ).toBeVisible();
  await a11y(page, "Release Production Complete");

  // Verify final state: item should show as released
  await page.getByRole("link", { name: "Übersicht" }).click();
  await expect(
    page.getByRole("region", { name: /PROJ-348/ }),
  ).toContainText("Production");
});

test("Stufe 2: Approval Rejection – Spec returns to DRAFT", async ({
  page,
  request,
}) => {
  await request.post("/api/demo/reset", { headers: { "X-Persona": "lena" } });

  // Start approval flow
  await page.goto("/items/PROJ-349");
  await asPersona(page, "Tom · Dev");
  await page.getByRole("button", { name: /Freigabe/ }).click();

  // Dev (Tom) rejects with comment
  await page.getByRole("button", { name: "Ablehnen" }).click();
  const textarea = page.locator("textarea").first();
  await textarea.fill("Spec ist nicht detailliert genug für die Implementierung");
  await page.getByRole("button", { name: "Ablehnen und speichern" }).click();

  // Verify spec returns to DRAFT
  await expect(
    page.getByRole("status").filter({ hasText: "Rückfrage" }),
  ).toBeVisible();
  await a11y(page, "After Rejection");
});

test("Stufe 2: Conditional Acceptance – requires follow-up testing", async ({
  page,
  request,
}) => {
  await request.post("/api/demo/reset", { headers: { "X-Persona": "lena" } });

  // Navigate to acceptance test
  await page.goto("/items/PROJ-350/abnahme");
  await asPersona(page, "Sarah · QA");
  await a11y(page, "Acceptance Initial");

  // QA runs test with conditional result (needs follow-up)
  await page.getByRole("button", { name: "Bedingt erfolgreich" }).click();
  const textarea = page.locator("textarea").first();
  await textarea.fill(
    "Feature funktioniert, aber Performance unter Last sollte nochmal getestet werden",
  );
  await page.getByRole("button", { name: "Speichern" }).click();

  // Verify conditional state
  await expect(page.getByRole("status")).toContainText("Bedingt");
  await a11y(page, "Conditional Acceptance");

  // Item should still allow re-testing
  await page.getByRole("button", { name: /Nachtest/ }).click();
  await expect(page.getByText("Test durchführen")).toBeVisible();
});

test("Stufe 2: Workflow Board & Approval Modal – Filterung und Entscheidung", async ({
  page,
  request,
}) => {
  await request.post("/api/demo/reset", { headers: { "X-Persona": "paul" } });

  await page.goto("/workflows/board");
  await expect(
    page.getByRole("heading", { level: 1, name: "Workflow Board" }),
  ).toBeVisible();
  await a11y(page, "Workflow Board Initial");

  // Filter buttons should be present
  await expect(page.getByRole("button", { name: /Alle/i })).toBeVisible();
  await expect(
    page.getByRole("button", { name: /Meine Freigaben/i }),
  ).toBeVisible();
  await expect(page.getByRole("button", { name: /Blockiert/i })).toBeVisible();

  // PROJ-365 is in 'proposal' stage awaiting Paul
  const card365 = page.getByTestId("board-card-PROJ-365");
  await expect(card365).toBeVisible();
  await card365.getByRole("button", { name: /Entscheiden/i }).click();

  // Approval modal opens
  const modal = page.getByTestId("approval-modal");
  await expect(modal).toBeVisible();
  await a11y(page, "Workflow Approval Modal");

  await modal.getByLabel(/Kommentar/i).fill("Fachlich durch PO freigegeben.");
  await modal.getByRole("button", { name: "Entscheidung senden" }).click();

  await expect(modal).toBeHidden();
});
