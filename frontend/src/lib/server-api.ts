import { cache } from "react";
import "server-only";
import type { BrandDetail, BrandSummary, FilterOptions, Page, Product, ProductDetail, RankingItem } from "./types";

const backendUrl = process.env.BACKEND_URL ?? "http://localhost:8080";

async function get<T>(path: string): Promise<T | null> {
  const response = await fetch(`${backendUrl}${path}`, { cache: "no-store" });
  if (response.status === 404) return null;
  if (!response.ok) throw new Error(`상품 API 오류: ${response.status}`);
  return response.json();
}

const isId = (id: string) => /^\d{1,18}$/.test(id);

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

// 화면과 탭 제목이 함께 쓰므로 한 번 그리는 동안 같은 조회를 두 번 보내지 않습니다.
export const getBrand = cache(async (id: string) => (isId(id) ? get<BrandDetail>(`/api/brands/${id}`) : null));

export async function getRanking(params: Record<string, string>): Promise<RankingItem[]> {
  const ranking = await get<RankingItem[]>(`/api/rankings?${new URLSearchParams(params)}`);
  if (!ranking) throw new Error("랭킹 API를 찾을 수 없습니다.");
  return ranking;
}

export async function getSimilar(id: number): Promise<Product[]> {
  return (await get<Product[]>(`/api/products/${id}/similar`)) ?? [];
}

/** 판매를 멈췄거나 없는 상품이면 null입니다. */
export const getProduct = cache(async (id: string) => (isId(id) ? get<ProductDetail>(`/api/products/${id}`) : null));
