import "server-only";
import type { BrandDetail, BrandSummary, FilterOptions, Page, Product, ProductDetail, RankingItem } from "./types";

const backendUrl = process.env.BACKEND_URL ?? "http://localhost:8080";

async function get<T>(path: string): Promise<T | null> {
  const response = await fetch(`${backendUrl}${path}`, { cache: "no-store" });
  if (response.status === 404) return null;
  if (!response.ok) throw new Error(`상품 API 오류: ${response.status}`);
  return response.json();
}

export async function getProducts(params: Record<string, string> | URLSearchParams): Promise<Page<Product>> {
  const page = await get<Page<Product>>(`/api/products?${new URLSearchParams(params)}`);
  if (!page) throw new Error("상품 API를 찾을 수 없습니다.");
  return page;
}

export async function getFilterOptions(params: Record<string, string>): Promise<FilterOptions> {
  const options = await get<FilterOptions>(`/api/products/filters?${new URLSearchParams(params)}`);
  if (!options) throw new Error("필터 API를 찾을 수 없습니다.");
  return options;
}

export async function getBrands(): Promise<BrandSummary[]> {
  const brands = await get<BrandSummary[]>("/api/brands");
  if (!brands) throw new Error("브랜드 API를 찾을 수 없습니다.");
  return brands;
}

export function getBrand(id: string) {
  return get<BrandDetail>(`/api/brands/${encodeURIComponent(id)}`);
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
