export function formatTimeInStage(seconds: number): string {
  if (seconds < 60) return '< 1 Min in Phase';
  const minutes = Math.floor(seconds / 60);
  if (minutes < 60) return `${minutes} Min in Phase`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours} Std in Phase`;
  const days = Math.floor(hours / 24);
  return `${days} ${days === 1 ? 'Tag' : 'Tage'} in Phase`;
}
