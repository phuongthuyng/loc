import { useLocalSearchParams } from "expo-router";
import { useBank } from "@/lib/api";
import type { Card } from "@/lib/types";

/** The card that the route names. */
export function useCard() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { data, error, mutate } = useBank<Card[]>("/cards");
  return { card: data?.find((c) => c.id === id), error, retry: () => mutate() };
}
