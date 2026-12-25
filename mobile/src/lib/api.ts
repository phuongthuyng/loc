import useSWR, { mutate, type SWRConfiguration } from "swr";
import type { ApiError, Options } from "./client";
import { client } from "./session";

export { ApiError } from "./client";

export const bank = <T>(path: string, options?: Options) => client.request<T>(path, options);

export function useBank<T>(path: string | null, options?: SWRConfiguration<T, ApiError>) {
  return useSWR<T, ApiError>(path, bank<T>, options);
}

/** After money moved, every balance and list on the screen may be out of date. */
export const reloadAll = () => mutate(() => true);
