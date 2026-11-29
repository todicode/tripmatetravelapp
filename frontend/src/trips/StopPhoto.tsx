import React, { useState } from 'react';
import { Image, View } from 'react-native';
import { Icon } from './tripUi';

/** Place photo that falls back to a pin (or disappears) when the image cannot be loaded. */
export default function StopPhoto({
  uri,
  width,
  height,
  background,
  icon,
  hideOnError = false,
}: {
  uri?: string;
  width: number | `${number}%`;
  height: number;
  background: string;
  icon: string;
  hideOnError?: boolean;
}) {
  const [failed, setFailed] = useState(false);
  if (hideOnError && (!uri || failed)) return null;
  return (
    <View
      style={{
        width,
        height,
        borderRadius: 8,
        overflow: 'hidden',
        backgroundColor: background,
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      {uri && !failed ? (
        <Image
          source={{ uri }}
          style={{ width: '100%', height: '100%' }}
          resizeMode="cover"
          onError={() => setFailed(true)}
        />
      ) : (
        <Icon name="map-marker-outline" color={icon} size={20} />
      )}
    </View>
  );
}
