export type Category = "TOP" | "OUTER" | "PANTS" | "SHOES" | "BAG";

export const CATEGORIES: { value: Category; label: string }[] = [
  { value: "OUTER", label: "아우터" },
  { value: "TOP", label: "상의" },
  { value: "PANTS", label: "바지" },
  { value: "SHOES", label: "신발" },
  { value: "BAG", label: "가방" },
];

export const SORTS = [
  { value: "POPULAR", label: "많이 팔린 순" },
  { value: "NEWEST", label: "새로 나온 순" },
  { value: "PRICE_ASC", label: "낮은 가격순" },
  { value: "PRICE_DESC", label: "높은 가격순" },
] as const;

export type Product = {
  id: number;
  brand: string;
  name: string;
  category: Category;
  listPrice: number;
  discountRate: number;
  salePrice: number;
  colorHex: string;
};

export type ProductOption = { id: number; size: string; stock: number };

export type ProductDetail = {
  product: Product;
  description: string;
  options: ProductOption[];
};

export type Page<T> = { items: T[]; page: number; totalPages: number; totalItems: number };

export type Member = { id: number; email: string; name: string };

export type CartLine = {
  id: number;
  productId: number;
  brand: string;
  name: string;
  category: Category;
  colorHex: string;
  size: string;
  unitPrice: number;
  quantity: number;
  stock: number;
};

export type Order = {
  id: number;
  status: "PAID";
  receiverName: string;
  phone: string;
  address: string;
  totalPrice: number;
  orderedAt: string;
  items: Omit<CartLine, "id" | "stock">[];
};

export type Review = { id: number; rating: number; content: string; author: string; createdAt: string };

export type ProductReviews = { averageRating: number | null; reviews: Page<Review> };

export type MyReview = { purchased: boolean; review: Review | null };

export const won = (value: number) => `${value.toLocaleString("ko-KR")}원`;

export const orderDate = (iso: string) =>
  new Date(iso).toLocaleString("ko-KR", {
    timeZone: "Asia/Seoul",
    dateStyle: "long",
    timeStyle: "short",
  });
