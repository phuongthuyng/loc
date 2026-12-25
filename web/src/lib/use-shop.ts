import { createContext, useContext } from "react";
import useSWR, { type SWRConfiguration } from "swr";
import { bank, type ApiError } from "./api";
import { may, type Permission } from "./orders";
import type { Order, Shop } from "./types";

const STORED = "loc-shop";

/** Somebody can work for several shops. The browser remembers the one they looked at last. */
export const rememberShop = (id: string) => localStorage.setItem(STORED, id);
export const rememberedShop = () => (typeof window === "undefined" ? null : localStorage.getItem(STORED));

export const ShopContext = createContext<Shop | null>(null);

export function useShop() {
  const shop = useContext(ShopContext);
  if (!shop) throw new Error("useShop needs the shop portal around it");
  return { shop, may: (permission: Permission) => may(shop.role, permission) };
}

/** Reads something of the current shop. A null path reads nothing. */
export function useShopData<T>(path: string | null, options?: SWRConfiguration<T, ApiError>) {
  const { shop } = useShop();
  return useSWR<T, ApiError>(path && [path, shop.id], ([url, id]: [string, string]) => bank<T>(url, { shop: id }), options);
}

/** The backend returns at most this many of the newest orders. */
export const ORDER_LIMIT = 100;

export const useOrders = () => useShopData<Order[]>(`/payment-requests?limit=${ORDER_LIMIT}`, { refreshInterval: 15_000 });
