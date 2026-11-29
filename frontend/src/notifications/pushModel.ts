export type PushTarget = { kind: 'chat'; conversationId: string } | { kind: 'friends' };

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Where a push should take the user; anything unrecognised is ignored. */
export function parsePushTarget(data: unknown): PushTarget | null {
  if (!data || typeof data !== 'object') return null;
  const { type, conversationId } = data as Record<string, unknown>;
  if (type === 'friend.request' || type === 'friend.accepted') return { kind: 'friends' };
  if (type !== 'chat.message' || typeof conversationId !== 'string') return null;
  return UUID.test(conversationId)
    ? { kind: 'chat', conversationId: conversationId.toLowerCase() }
    : null;
}

/** FCM delivers data both on the content and, for background messages, on the remote message. */
export function pushData(content: { data?: unknown } | undefined, trigger: unknown): unknown {
  if (parsePushTarget(content?.data)) return content?.data;
  const remote = (trigger as { remoteMessage?: { data?: unknown } } | null | undefined)
    ?.remoteMessage;
  return remote?.data;
}
