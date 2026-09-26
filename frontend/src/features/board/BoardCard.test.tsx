import { describe, it, expect, beforeEach, vi } from "vitest";
import { render, screen } from "@testing-library/react";
import { BrowserRouter } from "react-router";
import { BoardCard } from "./BoardCard";
import type { CardView } from "@/api/types";

vi.mock("@/shared/PersonaAvatar", () => ({
  PersonaAvatar: ({ persona }: { persona: { id: string; name: string } }) => (
    <div data-testid={`persona-${persona.id}`}>{persona.name}</div>
  ),
}));

const mockCard: CardView = {
  key: "PROJ-123",
  title: "Implement payment retry logic",
  category: "FEATURE",
  stage: "REVIEW",
  stageHint: "Waiting for approval",
  responsible: [
    { id: "p1", name: "Alice" },
    { id: "p2", name: "Bob" },
  ],
};

describe("BoardCard", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it("renders card with title and key", () => {
    render(
      <BrowserRouter>
        <BoardCard card={mockCard} stage="REVIEW" draggable={false} />
      </BrowserRouter>,
    );

    expect(screen.getByText("PROJ-123 · Feature")).toBeInTheDocument();
    expect(screen.getByText("Implement payment retry logic")).toBeInTheDocument();
  });

  it("displays stage hint", () => {
    render(
      <BrowserRouter>
        <BoardCard card={mockCard} stage="REVIEW" draggable={false} />
      </BrowserRouter>,
    );

    expect(screen.getByText("Waiting for approval")).toBeInTheDocument();
  });

  it("renders all responsible personas", () => {
    render(
      <BrowserRouter>
        <BoardCard card={mockCard} stage="REVIEW" draggable={false} />
      </BrowserRouter>,
    );

    expect(screen.getByTestId("persona-p1")).toBeInTheDocument();
    expect(screen.getByTestId("persona-p2")).toBeInTheDocument();
  });

  it("shows grip handle only when draggable", () => {
    const { rerender } = render(
      <BrowserRouter>
        <BoardCard card={mockCard} stage="REVIEW" draggable={false} />
      </BrowserRouter>,
    );

    expect(screen.queryByLabelText(/verschieben/)).not.toBeInTheDocument();

    rerender(
      <BrowserRouter>
        <BoardCard card={mockCard} stage="REVIEW" draggable={true} />
      </BrowserRouter>,
    );

    expect(screen.getByLabelText("PROJ-123 verschieben")).toBeInTheDocument();
  });

  it("links to item detail page", () => {
    render(
      <BrowserRouter>
        <BoardCard card={mockCard} stage="REVIEW" draggable={false} />
      </BrowserRouter>,
    );

    const link = screen.getByRole("link");
    expect(link).toHaveAttribute("href", "/items/PROJ-123");
  });

  it("applies correct category styling", () => {
    const { container } = render(
      <BrowserRouter>
        <BoardCard card={mockCard} stage="REVIEW" draggable={false} />
      </BrowserRouter>,
    );

    const cardDiv = container.querySelector('[class*="border-l-primary"]');
    expect(cardDiv).toBeInTheDocument();
  });

  it("applies correct styling for different categories", () => {
    const bugCard = { ...mockCard, category: "BUGFIX" };

    const { container } = render(
      <BrowserRouter>
        <BoardCard card={bugCard} stage="REVIEW" draggable={false} />
      </BrowserRouter>,
    );

    const cardDiv = container.querySelector('[class*="border-l-danger"]');
    expect(cardDiv).toBeInTheDocument();
  });

  it("handles cards without responsible personas", () => {
    const cardNoPersonas = { ...mockCard, responsible: undefined };

    render(
      <BrowserRouter>
        <BoardCard card={cardNoPersonas} stage="REVIEW" draggable={false} />
      </BrowserRouter>,
    );

    expect(screen.getByText("Implement payment retry logic")).toBeInTheDocument();
  });
});
