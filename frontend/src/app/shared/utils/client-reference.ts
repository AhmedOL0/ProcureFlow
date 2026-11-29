/**
 * Stable client reference for one money-adjacent mutation. The server keeps
 * it unique per tenant, so replaying the same reference is a no-op instead
 * of a double payment or receipt.
 */
export function newClientReference(prefix: string): string {
  const id =
    typeof crypto !== 'undefined' && 'randomUUID' in crypto
      ? crypto.randomUUID()
      : `${Date.now()}-${Math.random().toString(36).slice(2)}`;
  return `${prefix}-${id}`.slice(0, 100);
}
