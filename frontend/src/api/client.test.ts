import { toApiError } from './problem';

test('übernimmt Feldfehler aus ProblemDetail', () => {
  const e = toApiError(new Response(null, { status: 400 }), { title: 'Eingabe prüfen', detail: 'Bitte prüfen.', fields: { title: 'Bitte einen Titel angeben.' } });
  expect(e.status).toBe(400);
  expect(e.fields.title).toBe('Bitte einen Titel angeben.');
  expect(e.message).toBe('Bitte prüfen.');
});

test('liefert verständlichen Text bei unbekanntem Fehler', () => {
  const e = toApiError(new Response(null, { status: 500 }), null);
  expect(e.detail).toBe('Etwas ist schiefgelaufen. Bitte erneut versuchen.');
});
