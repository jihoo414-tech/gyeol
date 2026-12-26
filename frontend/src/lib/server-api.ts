import "server-only";
import type { Page, Product, ProductDetail, RankingItem } from "./types";

const backendUrl = process.env.BACKEND_URL ?? "http://localhost:8080";

async function get<T>(path: string): Promise<T | null> {
  const response = await fetch(`${backendUrl}${path}`, { cache: "no-store" });
  if (response.status === 404) return null;
  if (!response.ok) throw new Error(`상품 API 오류: ${response.status}`);
  return response.json();
}

export async function getProducts(params: Record<string, string>): Promise<Page<Product>> {
  const page = await get<Page<Product>>(`/api/products?${new URLSearchParams(params)}`);
  if (!page) throw new Error("상품 API를 찾을 수 없습니다.");
  return page;
}

export async function getRanking(params: Record<string, string>): Promise<RankingItem[]> {
  const ranking = await get<RankingItem[]>(`/api/rankings?${new URLSearchParams(params)}`);
  if (!ranking) throw new Error("랭킹 API를 찾을 수 없습니다.");
  return ranking;
}

export async function getSimilar(id: number): Promise<Product[]> {
  return (await get<Product[]>(`/api/products/${id}/similar`)) ?? [];
}

export function getProduct(id: string) {
  return get<ProductDetail>(`/api/products/${encodeURIComponent(id)}`);
}
