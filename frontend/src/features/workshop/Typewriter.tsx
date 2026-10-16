import { useEffect, useState } from 'react';

export function Typewriter({ text, animate }: { text: string; animate: boolean }) {
  const reduce = typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
  const [shown, setShown] = useState(animate && !reduce ? 0 : text.length);
  useEffect(() => {
    if (shown >= text.length) return;
    const t = setTimeout(() => setShown((n) => Math.min(text.length, n + 3)), 15);
    return () => clearTimeout(t);
  }, [shown, text]);
  return (
    <>
      <span aria-hidden>{text.slice(0, shown)}</span>
      <span className="sr-only">{text}</span>
    </>
  );
}
