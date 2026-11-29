import * as Notifications from 'expo-notifications';
import { Platform } from 'react-native';
import type { AuthorizedRequest } from '../auth/session';
import { parsePushTarget, pushData } from './pushModel';

// Must match the channel ids the backend puts on FCM messages.
const CHANNELS = [
  { id: 'chat', name: 'Tin nhắn' },
  { id: 'social', name: 'Bạn bè' },
];
let openConversation: string | null = null;

/** The visible conversation already shows its messages, so its pushes stay silent. */
export function setOpenConversation(id: string | null) {
  openConversation = id;
}

Notifications.setNotificationHandler({
  handleNotification: async (notification) => {
    const target = parsePushTarget(
      pushData(notification.request.content, notification.request.trigger),
    );
    const show = target?.kind !== 'chat' || target.conversationId !== openConversation;
    return {
      shouldShowBanner: show,
      shouldShowList: show,
      shouldPlaySound: show,
      shouldSetBadge: false,
    };
  },
});

export function pushTargetOf(response: Notifications.NotificationResponse) {
  const { content, trigger } = response.notification.request;
  return parsePushTarget(pushData(content, trigger));
}

async function sendToken(request: AuthorizedRequest, fcmToken: string | null) {
  try {
    await request<void>('/users/me/device/push-token', { fcmToken }, 'PUT');
  } catch (error) {
    // Push is optional; the next launch or token refresh retries.
    console.warn('Không đăng ký được thông báo đẩy', error);
  }
}

/** Registers this device's FCM token for the signed-in account. Returns the cleanup callback. */
export async function registerPush(request: AuthorizedRequest): Promise<() => void> {
  if (Platform.OS !== 'android') return () => {};
  try {
    for (const channel of CHANNELS)
      await Notifications.setNotificationChannelAsync(channel.id, {
        name: channel.name,
        importance: Notifications.AndroidImportance.HIGH,
      });
    let { status, canAskAgain } = await Notifications.getPermissionsAsync();
    if (status !== 'granted' && canAskAgain)
      status = (await Notifications.requestPermissionsAsync()).status;
    if (status !== 'granted') {
      await sendToken(request, null);
      return () => {};
    }
    const token = await Notifications.getDevicePushTokenAsync();
    await sendToken(request, String(token.data));
    const subscription = Notifications.addPushTokenListener((next) => {
      void sendToken(request, String(next.data));
    });
    return () => subscription.remove();
  } catch (error) {
    console.warn('Thiết bị này chưa nhận được thông báo đẩy', error);
    return () => {};
  }
}
