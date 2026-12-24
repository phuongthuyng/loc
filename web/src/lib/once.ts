/** Runs {@code work} once per key. Later callers get the same result until it is {@code keepMs} old. Failures are not kept. */
export function once<T>(work: (key: string) => Promise<T>, keepMs: number): (key: string) => Promise<T> {
  const running = new Map<string, Promise<T>>();
  return (key) => {
    const known = running.get(key);
    if (known) return known;
    const result = work(key);
    running.set(key, result);
    result.then(
      () => setTimeout(() => running.delete(key), keepMs).unref?.(),
      () => running.delete(key),
    );
    return result;
  };
}
