/** The browser is only used to develop and test the app. It has no keychain, so nothing outlives the tab. */
export const load = async (key: string) => sessionStorage.getItem(key);

export async function store(key: string, value: string | null) {
  if (value === null) sessionStorage.removeItem(key);
  else sessionStorage.setItem(key, value);
}
