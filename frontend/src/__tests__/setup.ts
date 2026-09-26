import { vi } from 'vitest';
import { render as rtlRender } from '@testing-library/react';
import type { RenderOptions } from '@testing-library/react';
import React from 'react';

// Mock PersonaProvider for tests
vi.mock('@/app/PersonaProvider', () => ({
  getPersonaId: vi.fn(() => 'test-persona'),
}));

// Mock fetch globally with type safety
global.fetch = vi.fn();

// Test render with providers (if you add providers later)
export function render(component: React.ReactElement, options?: RenderOptions) {
  return rtlRender(component, { ...options });
}

// Mock fetch response builder
export function mockFetchResponse(body: unknown, status = 200, headers = {}) {
  const blob = new Blob([JSON.stringify(body)], { type: 'application/json' });
  return new Response(blob, {
    status,
    headers: { 'content-type': 'application/json', ...headers },
  });
}

// Mock SSE stream builder
export function mockSseStream(events: Array<{ event: string; data: unknown }>) {
  const encoder = new TextEncoder();
  const messages = events.map((e) => `event: ${e.event}\ndata: ${JSON.stringify(e.data)}`).join('\n\n');
  const chunks = [messages + '\n\n'].map((m) => encoder.encode(m));

  let chunkIndex = 0;
  const readable = new ReadableStream({
    start(controller) {
      // Empty - pull will handle it
    },
    async pull(controller) {
      if (chunkIndex < chunks.length) {
        controller.enqueue(chunks[chunkIndex]);
        chunkIndex++;
      } else {
        controller.close();
      }
    },
  });

  return new Response(readable, {
    status: 200,
    headers: { 'content-type': 'text/event-stream' },
  });
}

// Mock API error response
export function mockErrorResponse(status: number, title: string, detail: string) {
  return new Response(JSON.stringify({ status, title, detail }), {
    status,
    headers: { 'content-type': 'application/problem+json' },
  });
}

// Reset mocks between tests
export function resetMocks() {
  vi.clearAllMocks();
}
