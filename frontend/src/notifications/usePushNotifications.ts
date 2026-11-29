import * as Notifications from 'expo-notifications';
import { useEffect } from 'react';
import type { AuthorizedRequest } from '../auth/session';
import type { PushTarget } from './pushModel';
import { pushTargetOf, registerPush, setOpenConversation } from './pushNotifications';

// Survives the home screen remounting after a re-login, so one tap opens a chat only once.
let handledResponse = '';

export function usePushNotifications({
  request,
  userId,
  openConversationId,
  onOpenTarget,
}: {
  request: AuthorizedRequest;
  userId: string;
  openConversationId: string | null;
  onOpenTarget: (target: PushTarget) => void;
}) {
  useEffect(() => {
    let cancelled = false;
    let cleanup = () => {};
    void registerPush(request).then((stop) => {
      if (cancelled) stop();
      else cleanup = stop;
    });
    return () => {
      cancelled = true;
      cleanup();
    };
  }, [request, userId]);

  useEffect(() => {
    setOpenConversation(openConversationId);
    return () => setOpenConversation(null);
  }, [openConversationId]);

  const response = Notifications.useLastNotificationResponse();
  useEffect(() => {
    if (!response) return;
    const key = `${response.notification.request.identifier}:${response.notification.date}`;
    if (key === handledResponse) return;
    handledResponse = key;
    const target = pushTargetOf(response);
    if (target) onOpenTarget(target);
  }, [response]);
}
