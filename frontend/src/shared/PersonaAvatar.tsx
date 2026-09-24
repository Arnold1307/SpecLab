export function PersonaAvatar({ persona, size = 'sm' }: { persona: { name: string; avatarColor: string }; size?: 'sm' | 'md' }) {
  const dim = size === 'sm' ? 'size-6 text-xs' : 'size-8 text-sm';
  return (
    <span
      title={persona.name}
      aria-label={persona.name}
      role="img"
      className={`inline-flex ${dim} items-center justify-center rounded-full font-semibold text-white`}
      style={{ backgroundColor: persona.avatarColor }}
    >
      {persona.name.charAt(0)}
    </span>
  );
}
