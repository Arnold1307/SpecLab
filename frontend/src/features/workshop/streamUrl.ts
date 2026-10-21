/** Stream-Endpunkt der Werkstatt; der Modus „mit Doku“ (/grill-with-docs) reist als Abfrageparameter mit. */
export function workshopStreamUrl(sessionId: string, action: 'next' | 'answers', withDocs: boolean): string {
  return `/api/workshops/${sessionId}/${action}?withDocs=${withDocs}`;
}
