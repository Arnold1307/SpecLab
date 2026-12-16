export function PersonaAvatar({
  persona,
  size = 'sm',
}: {
  persona: { name?: string; avatarColor?: string };
  size?: 'sm' | 'md';
}) {
  const dim = size === 'sm' ? 'size-6 text-xs' : 'size-8 text-sm';
  const name = persona.name ?? '?';
  const color = persona.avatarColor ?? 'var(--muted-foreground)';
  return (
    <span
      title={name}
      aria-label={name}
      role="img"
      className={`inline-flex ${dim} items-center justify-center rounded-full font-semibold text-white`}
      style={{ backgroundColor: color }}
    >
      {name.charAt(0)}
    </span>
  );
}
