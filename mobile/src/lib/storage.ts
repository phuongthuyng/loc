import * as SecureStore from "expo-secure-store";

/** In the keychain of iOS or the keystore of Android, and never part of a backup or a move to another phone. */
const options = { keychainAccessible: SecureStore.WHEN_UNLOCKED_THIS_DEVICE_ONLY };

export const load = (key: string) => SecureStore.getItemAsync(key, options);

export const store = (key: string, value: string | null) =>
  value === null ? SecureStore.deleteItemAsync(key, options) : SecureStore.setItemAsync(key, value, options);
