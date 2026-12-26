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
  brandId: number;
  brand: string;
  name: string;
  category: Category;
  listPrice: number;
  discountRate: number;
  salePrice: number;
  colorHex: string;
  /** 대표 사진. 없으면 분류별 그림을 보여 줍니다. */
  imageId: string | null;
  /** 리뷰가 없으면 null */
  averageRating: number | null;
  reviewCount: number;
};

export const imageSrc = (imageId: string) => `/api/images/${imageId}`;

export type ProductOption = { id: number; size: string; stock: number };

export type ProductDetail = {
  product: Product;
  description: string;
  options: ProductOption[];
  imageIds: string[];
};

/** 필터에서 고를 수 있는 항목. 상품이 없으면 가격은 null입니다. */
export type FilterOptions = {
  brands: { id: number; name: string }[];
  sizes: string[];
  minPrice: number | null;
  maxPrice: number | null;
};

export type BrandSummary = { id: number; name: string; productCount: number };

export type BrandDetail = { id: number; name: string; categories: Category[] };

export type Page<T> = { items: T[]; page: number; totalPages: number; totalItems: number };

export type Member = { id: number; email: string; name: string; role: "USER" | "ADMIN" };

export type CartLine = {
  id: number;
  productId: number;
  brand: string;
  name: string;
  category: Category;
  colorHex: string;
  imageId: string | null;
  size: string;
  unitPrice: number;
  quantity: number;
  stock: number;
};

export type Address = { id: number; receiverName: string; phone: string; address: string; isDefault: boolean };

export const ORDER_STATUS = {
  PAID: "결제 완료",
  PREPARING: "배송 준비 중",
  SHIPPING: "배송 중",
  DELIVERED: "배송 완료",
  CANCELED: "취소됨",
} as const;

export type OrderStatus = keyof typeof ORDER_STATUS;

/** 취소를 뺀 진행 순서 */
export const SHIPPING_STEPS: OrderStatus[] = ["PAID", "PREPARING", "SHIPPING", "DELIVERED"];

export const RETURN_STATUS = {
  REQUESTED: "반품 신청됨",
  COMPLETED: "반품 완료",
  REJECTED: "반품 거절",
} as const;

export type ReturnStatus = keyof typeof RETURN_STATUS;

export const RETURN_REASON = {
  CHANGE_OF_MIND: "단순 변심",
  SIZE: "사이즈가 맞지 않음",
  DEFECT: "상품 불량",
  WRONG_ITEM: "다른 상품이 배송됨",
} as const;

export type ReturnReason = keyof typeof RETURN_REASON;

export type ReturnInfo = {
  id: number;
  status: ReturnStatus;
  quantity: number;
  reason: ReturnReason;
  detail: string | null;
  refundPrice: number;
  rejectReason: string | null;
  requestedAt: string;
  processedAt: string | null;
};

export type AdminReturn = {
  info: ReturnInfo;
  orderId: number;
  receiverName: string;
  phone: string;
  address: string;
  productName: string;
  size: string;
};

/** returnableQuantity는 지금 반품을 신청할 수 있는 수량입니다. 기간이 지나면 0입니다. */
export type OrderItem = Omit<CartLine, "stock"> & { returnableQuantity: number; returns: ReturnInfo[] };

export type Order = {
  id: number;
  status: OrderStatus;
  receiverName: string;
  phone: string;
  address: string;
  totalPrice: number;
  discountPrice: number;
  couponName: string | null;
  orderedAt: string;
  returnableUntil: string | null;
  items: OrderItem[];
};

export type Review = { id: number; rating: number; content: string; author: string; createdAt: string };

export const REVIEW_SORTS = [
  { value: "NEWEST", label: "최신순" },
  { value: "RATING_DESC", label: "별점 높은 순" },
  { value: "RATING_ASC", label: "별점 낮은 순" },
] as const;

export type ReviewSort = (typeof REVIEW_SORTS)[number]["value"];

export type ProductReviews = { averageRating: number | null; reviews: Page<Review> };

export type MyReview = { purchased: boolean; review: Review | null };

export type Coupon = {
  id: number;
  name: string;
  discountType: "FIXED" | "PERCENT";
  discountValue: number;
  minOrderPrice: number;
  maxDiscountPrice: number | null;
  expiresAt: string;
};

export type AvailableCoupon = { coupon: Coupon; soldOut: boolean; received: boolean };

export type MyCoupon = { id: number; coupon: Coupon; used: boolean; expired: boolean };

/** 화면에 미리 보여 줄 할인 금액. 실제 금액은 주문할 때 서버(Coupon.discountFor)가 같은 규칙으로 정합니다. */
export function couponDiscount(coupon: Coupon, orderPrice: number) {
  if (orderPrice < coupon.minOrderPrice) return 0;
  const discount =
    coupon.discountType === "FIXED"
      ? coupon.discountValue
      : Math.floor(Math.floor((orderPrice * coupon.discountValue) / 100) / 10) * 10;
  return Math.min(discount, coupon.maxDiscountPrice ?? Infinity, orderPrice);
}

export const PERIODS = [
  { value: "DAILY", label: "1일" },
  { value: "WEEKLY", label: "7일" },
  { value: "MONTHLY", label: "30일" },
] as const;

export type RankingItem = { product: Product; sold: number };

export type AdminProduct = { product: Product; onSale: boolean; totalStock: number };

export type AdminProductDetail = ProductDetail & { onSale: boolean };

export type AdminCoupon = { coupon: Coupon; totalQuantity: number; issuedQuantity: number; expired: boolean };

export type DailySales = { date: string; netSales: number; orderCount: number };

/** productAmount - couponDiscount = paid, paid - refunded = netSales. 취소한 주문은 canceled 값에만 들어갑니다. */
export type SalesReport = {
  from: string;
  to: string;
  summary: {
    productAmount: number;
    couponDiscount: number;
    paid: number;
    refunded: number;
    netSales: number;
    orderCount: number;
    canceledCount: number;
    canceledAmount: number;
  };
  returns: { delivered: number; returned: number };
  daily: DailySales[];
  topProducts: {
    productId: number;
    brand: string;
    name: string;
    sold: number;
    returned: number;
    amount: number;
  }[];
};

export type StockGroup = {
  total: number;
  options: { productId: number; brand: string; name: string; size: string; stock: number }[];
};

export type StockReport = { lowStockLimit: number; low: StockGroup; soldOut: StockGroup };

export const won = (value: number) => `${value.toLocaleString("ko-KR")}원`;

export const orderDate = (iso: string) =>
  new Date(iso).toLocaleString("ko-KR", {
    timeZone: "Asia/Seoul",
    dateStyle: "long",
    timeStyle: "short",
  });
