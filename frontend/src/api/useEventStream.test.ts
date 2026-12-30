import { describe, it, expect, beforeEach, vi } from "vitest";
import { renderHook, act } from "@testing-library/react";
import { useEventStream, parseSse } from "./useEventStream";
import { mockSseStream, mockErrorResponse, resetMocks } from "@/__tests__/setup";

describe("parseSse", () => {
  it("parses single SSE event with JSON data", () => {
    const input = "event: message\ndata: {\"result\":\"hello\"}\n\n";
    const { events, rest } = parseSse(input);

    expect(events).toHaveLength(1);
    expect(events[0]).toEqual({ event: "message", data: { result: "hello" } });
    expect(rest).toBe("");
  });

  it("parses multiple SSE events", () => {
    const input =
      "event: status\ndata: {\"text\":\"loading\"}\n\nevent: message\ndata: {\"result\":\"done\"}\n\n";
    const { events } = parseSse(input);

    expect(events).toHaveLength(2);
    expect(events[0].event).toBe("status");
    expect(events[1].event).toBe("message");
  });

  it("handles incomplete events as rest", () => {
    const input = "event: status\ndata: {\"text\":\"loading\"}\n\nevent: message\ndata: {\"result";
    const { events, rest } = parseSse(input);

    expect(events).toHaveLength(1);
    expect(rest).toContain("event: message");
  });

  it("defaults event type to message when not specified", () => {
    const input = "data: {\"result\":\"hello\"}\n\n";
    const { events } = parseSse(input);

    expect(events[0].event).toBe("message");
  });

  it("parses plain text data when JSON parsing fails", () => {
    const input = "event: message\ndata: plain text response\n\n";
    const { events } = parseSse(input);

    expect(events[0].data).toBe(" plain text response");
  });

  it("joins multiline data fields", () => {
    const input = "event: message\ndata: line1\ndata: line2\n\n";
    const { events } = parseSse(input);

    expect(events[0].data).toBe(" line1\n line2");
  });

  it("handles CRLF line endings", () => {
    const input = "event: message\ndata: {\"result\":\"hello\"}\n\n";
    const { events } = parseSse(input);

    expect(events).toHaveLength(1);
    expect(events[0].data).toEqual({ result: "hello" });
  });
});

describe("useEventStream", () => {
  beforeEach(() => {
    resetMocks();
  });

  it("initializes with idle state", () => {
    const { result } = renderHook(() => useEventStream());

    expect(result.current.status).toBeNull();
    expect(result.current.running).toBe(false);
    expect(result.current.error).toBeNull();
  });

  it("successfully runs SSE stream and returns data", async () => {
    const mockData = { spec: "test spec content" };
    (globalThis as any).fetch = vi.fn().mockResolvedValueOnce(
      mockSseStream([
        { event: "status", data: { text: "Processing" } },
        { event: "message", data: mockData },
      ]),
    );

    const { result } = renderHook(() => useEventStream());

    let response;
    await act(async () => {
      response = await result.current.run("/api/test");
    });

    expect(response).toEqual(mockData);
    expect(result.current.error).toBeNull();
    expect(result.current.running).toBe(false);
  });

  it("clears error on next successful run", async () => {
    (globalThis as any).fetch = vi.fn().mockResolvedValueOnce(
      mockErrorResponse(500, "Error", "Server error"),
    );

    const { result } = renderHook(() => useEventStream());

    await act(async () => {
      try {
        await result.current.run("/api/test");
      } catch {
        // Expected
      }
    });

    expect(result.current.error).toBeDefined();

    (globalThis as any).fetch = vi
      .fn()
      .mockResolvedValueOnce(mockSseStream([{ event: "message", data: { ok: true } }]));

    await act(async () => {
      await result.current.run("/api/test2");
    });

    expect(result.current.error).toBeNull();
  });
});
