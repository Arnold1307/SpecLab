export default function ComingSoonPage({ title, stage }: { title: string; stage: 2 | 3 }) {
  return (
    <section className="mx-auto max-w-xl rounded-xl border border-border bg-card p-8 text-center">
      <h1 className="text-xl font-semibold">{title}</h1>
      <p className="mt-2 text-muted-foreground">Dieser Bereich kommt in Ausbaustufe {stage}.</p>
    </section>
  );
}
