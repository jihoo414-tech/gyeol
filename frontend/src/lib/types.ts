export type Category = "TOP" | "OUTER" | "PANTS" | "SHOES" | "BAG";

export const CATEGORIES: { value: Category; label: string }[] = [
  { value: "OUTER", label: "아우터" },
  { value: "TOP", label: "상의" },
  { value: "PANTS", label: "바지" },
  { value: "SHOES", label: "신발" },
  { value: "BAG", label: "가방" },
];

/** 하위 분류. 서버의 SubCategory와 같은 값을 씁니다. */
export const SUB_CATEGORIES = [
  { value: "JACKET", label: "재킷", category: "OUTER" },
  { value: "COAT", label: "코트", category: "OUTER" },
  { value: "PADDING", label: "패딩", category: "OUTER" },
  { value: "CARDIGAN", label: "카디건", category: "OUTER" },
  { value: "OUTER_ETC", label: "기타 아우터", category: "OUTER" },
  { value: "TSHIRT", label: "티셔츠", category: "TOP" },
  { value: "SHIRT", label: "셔츠", category: "TOP" },
  { value: "KNIT", label: "니트", category: "TOP" },
  { value: "SWEATSHIRT", label: "스웨트셔츠", category: "TOP" },
  { value: "HOODIE", label: "후드", category: "TOP" },
  { value: "TOP_ETC", label: "기타 상의", category: "TOP" },
  { value: "DENIM", label: "데님", category: "PANTS" },
  { value: "SLACKS", label: "슬랙스", category: "PANTS" },
  { value: "COTTON_PANTS", label: "면바지", category: "PANTS" },
  { value: "CARGO_PANTS", label: "카고 팬츠", category: "PANTS" },
  { value: "TRAINING_PANTS", label: "트레이닝 팬츠", category: "PANTS" },
  { value: "SHORTS", label: "반바지", category: "PANTS" },
  { value: "PANTS_ETC", label: "기타 바지", category: "PANTS" },
  { value: "SNEAKERS", label: "스니커즈", category: "SHOES" },
  { value: "DRESS_SHOES", label: "구두", category: "SHOES" },
  { value: "BOOTS", label: "부츠", category: "SHOES" },
  { value: "OUTDOOR_SHOES", label: "등산화", category: "SHOES" },
  { value: "SANDALS", label: "샌들", category: "SHOES" },
  { value: "SHOES_ETC", label: "기타 신발", category: "SHOES" },
  { value: "TOTE_BAG", label: "토트백", category: "BAG" },
  { value: "BACKPACK", label: "백팩", category: "BAG" },
  { value: "SHOULDER_BAG", label: "숄더백", category: "BAG" },
  { value: "CROSSBODY_BAG", label: "크로스백", category: "BAG" },
  { value: "BAG_ETC", label: "기타 가방", category: "BAG" },
] as const satisfies { value: string; label: string; category: Category }[];

export type SubCategory = (typeof SUB_CATEGORIES)[number]["value"];

export const SORTS = [
  { value: "POPULAR", label: "많이 팔린 순" },
  { value: "NEWEST", label: "새로 나온 순" },
  { value: "PRICE_ASC", label: "낮은 가격순" },
  { value: "PRICE_DESC", label: "높은 가격순" },
] as const;

/** 세일 화면에서 고르는 순서. 마감 임박순은 타임세일 상품에만 쓸 수 있습니다. */
export const SALE_SORTS = [{ value: "ENDING_SOON", label: "마감 임박순" }, ...SORTS] as const;

export type ProductSort = (typeof SALE_SORTS)[number]["value"];

/** 한정 발매 정보. opened는 서버가 응답할 때 판매를 시작했는지입니다. */
export type Release = { opensAt: string; limitPerMember: number; opened: boolean };

/** 진행 중인 타임세일. 할인율과 가격은 상품의 값이 이미 세일 값입니다. */
export type TimeSale = { endsAt: string };

/** 한정 발매 대기열에서의 내 자리. ticket이 null이면 줄을 세우지 않는 상품입니다. */
export type QueuePlace = {
  status: "WAITING" | "ADMITTED" | "SOLD_OUT";
  ticket: string | null;
  ahead: number;
  expiresAt: string | null;
  pollAfterMs: number;
};

export type Product = {
  id: number;
  brandId: number;
  brand: string;
  name: string;
  category: Category;
  subCategory: SubCategory;
  listPrice: number;
  discountRate: number;
  salePrice: number;
  colorHex: string;
  /** 대표 사진. 없으면 분류별 그림을 보여 줍니다. */
  imageId: string | null;
  /** 리뷰가 없으면 null */
  averageRating: number | null;
  reviewCount: number;
  /** 한정 발매가 아니면 null */
  release: Release | null;
  /** 타임세일 중이 아니면 null */
  timeSale: TimeSale | null;
};

export const imageSrc = (imageId: string) => `/api/images/${imageId}`;

export type ProductOption = { id: number; size: string; stock: number };

export type ProductDetail = {
  product: Product;
  description: string;
  options: ProductOption[];
  imageIds: string[];
};

/** interests는 추천의 바탕이 된 하위 분류로, 관심이 큰 순서입니다. */
export type Recommendation = { interests: SubCategory[]; products: Product[] };

/** 필터에서 고를 수 있는 항목. 상품이 없으면 가격은 null입니다. */
export type FilterOptions = {
  /** 고른 하위 분류와 상관없이, 분류 안에 상품이 있는 하위 분류 */
  subCategories: SubCategory[];
  brands: { id: number; name: string }[];
  sizes: string[];
  minPrice: number | null;
  maxPrice: number | null;
};

export type BrandSummary = { id: number; name: string; productCount: number };

export type BrandDetail = { id: number; name: string; categories: Category[] };

export type Page<T> = { items: T[]; page: number; totalPages: number; totalItems: number };

export type ManagedBrand = { id: number; name: string };

/** brand는 맡은 브랜드입니다. 브랜드 담당자가 아니면 null입니다. */
export type Member = { id: number; email: string; name: string; role: "USER" | "ADMIN"; brand: ManagedBrand | null };

/** onSale이 false면 판매를 멈춘 상품이라 상품 화면이 없고, stock은 0입니다. */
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
  onSale: boolean;
  release: Release | null;
  timeSale: TimeSale | null;
};

export type Address = { id: number; receiverName: string; phone: string; address: string; isDefault: boolean };

export const ORDER_STATUS = {
  PAYMENT_PENDING: "결제 확인 중",
  PAYMENT_FAILED: "결제 실패",
  PAID: "결제 완료",
  PREPARING: "배송 준비 중",
  SHIPPING: "배송 중",
  DELIVERED: "배송 완료",
  CANCELED: "취소됨",
} as const;

export type OrderStatus = keyof typeof ORDER_STATUS;

/** 결제한 뒤의 진행 순서 */
export const SHIPPING_STEPS: OrderStatus[] = ["PAID", "PREPARING", "SHIPPING", "DELIVERED"];

/** 결제창에서 돌아온 결제의 상태. message는 결제하지 못한 이유입니다. */
export type PaymentState = {
  status: "READY" | "CONFIRMING" | "PAID" | "FAILED";
  orderId: number | null;
  message: string | null;
};

export const REFUND_STATUS = {
  FAILED: "실패",
  PENDING: "처리 중",
  DONE: "완료",
} as const;

export type RefundStatus = keyof typeof REFUND_STATUS;

export type Refund = {
  id: number;
  orderId: number;
  amount: number;
  reason: string;
  status: RefundStatus;
  attempts: number;
  nextAttemptAt: string | null;
  lastError: string | null;
  createdAt: string;
  finishedAt: string | null;
};

/** 주문의 결제 수단과 환불. 모의로 주문했으면 method가 null입니다. */
export type OrderPayment = {
  method: string | null;
  refunds: Pick<Refund, "amount" | "reason" | "status" | "finishedAt">[];
};

/** 반품과 교환이 함께 쓰는 처리 상태 */
export const RETURN_STATUS = {
  REQUESTED: "신청됨",
  COMPLETED: "완료",
  REJECTED: "거절",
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
  /** 교환해서 받을 사이즈. 반품이면 null입니다. */
  exchangeSize: string | null;
  refundPrice: number;
  refundPoints: number;
  /** 반품을 완료하면서 되돌린 구매 적립금 */
  revokedPoints: number;
  rejectReason: string | null;
  requestedAt: string;
  processedAt: string | null;
};

export const returnKind = (info: ReturnInfo) => (info.exchangeSize === null ? "반품" : "교환");

/** 예: 반품 신청됨, 교환 완료 */
export const returnStatus = (info: ReturnInfo) => `${returnKind(info)} ${RETURN_STATUS[info.status]}`;

export type AdminReturn = {
  info: ReturnInfo;
  orderId: number;
  receiverName: string;
  phone: string;
  address: string;
  productName: string;
  size: string;
};

/** onSale이 false면 상품 화면이 없습니다. returnableQuantity는 지금 반품이나 교환을 신청할 수 있는 수량입니다. 기간이 지나면 0입니다. */
export type OrderItem = Omit<CartLine, "stock" | "release" | "timeSale"> & {
  returnableQuantity: number;
  returns: ReturnInfo[];
};

export type Order = {
  id: number;
  status: OrderStatus;
  receiverName: string;
  phone: string;
  address: string;
  totalPrice: number;
  discountPrice: number;
  couponName: string | null;
  usedPoints: number;
  /** 배송이 끝나면 쌓이는 적립금 */
  rewardPoints: number;
  orderedAt: string;
  cancelable: boolean;
  /** 배송이 끝나지 않았으면 null */
  returnableUntil: string | null;
  /** 여러 브랜드가 섞여 플랫폼이 한 번에 배송하는 주문 */
  platformShipping: boolean;
  items: OrderItem[];
};

/**
 * 브랜드 담당자가 보는 주문. 자기 브랜드의 상품만 있고, productAmount는 할인을 빼기 전 금액입니다.
 * 플랫폼이 배송하는 주문은 받는 분의 정보가 null입니다.
 */
export type BrandShipment = {
  id: number;
  orderId: number;
  status: OrderStatus;
  platformShipping: boolean;
  receiverName: string | null;
  phone: string | null;
  address: string | null;
  orderedAt: string;
  productAmount: number;
  items: { name: string; size: string; quantity: number }[];
};

/** 관리자가 보는 브랜드와 담당자. inviteExpiresAt은 지금 쓸 수 있는 초대가 없으면 null입니다. */
export type BrandPartners = {
  id: number;
  name: string;
  commissionRate: number;
  productCount: number;
  managers: { memberId: number; name: string; email: string }[];
  inviteExpiresAt: string | null;
};

export type Review = {
  id: number;
  rating: number;
  content: string;
  author: string;
  createdAt: string;
  imageIds: string[];
};

export const REVIEW_SORTS = [
  { value: "NEWEST", label: "최신순" },
  { value: "RATING_DESC", label: "별점 높은 순" },
  { value: "RATING_ASC", label: "별점 낮은 순" },
] as const;

export type ReviewSort = (typeof REVIEW_SORTS)[number]["value"];

export type ProductReviews = { averageRating: number | null; reviews: Page<Review> };

export type MyReview = { purchased: boolean; review: Review | null };

/** hidden이 true면 관리자가 숨겨 올린 사람과 관리자에게만 보입니다. */
export type Snap = { id: number; imageId: string; author: string; likeCount: number; hidden: boolean };

/** products에는 지금 판매하는 상품만 있습니다. */
export type SnapDetail = {
  snap: Snap;
  content: string;
  createdAt: string;
  products: Product[];
  liked: boolean;
  reported: boolean;
  mine: boolean;
};

export const SNAP_SORTS = [
  { value: "NEWEST", label: "최신순" },
  { value: "POPULAR", label: "좋아요 많은 순" },
] as const;

export type SnapSort = (typeof SNAP_SORTS)[number]["value"];

export const REPORT_REASON = {
  INAPPROPRIATE: "불쾌하거나 부적절한 사진",
  STOLEN: "다른 사람의 사진을 가져옴",
  ADVERTISEMENT: "광고이거나 상품과 관련 없음",
  ETC: "그 밖의 이유",
} as const;

export type ReportReason = keyof typeof REPORT_REASON;

/** reports에는 아직 확인하지 않은 신고만 있습니다. */
export type AdminSnap = {
  snap: Snap;
  content: string;
  createdAt: string;
  reports: { id: number; reason: ReportReason; createdAt: string }[];
};

export type MemberGrade = "BRONZE" | "SILVER" | "GOLD" | "PLATINUM";

/** tiers는 낮은 등급부터 옵니다. */
export type MyGrade = {
  grade: MemberGrade;
  purchasePrice: number;
  periodMonths: number;
  tiers: { grade: MemberGrade; label: string; minPurchasePrice: number; pointRate: number }[];
};

/** 볼 수 없는 비밀글이면 content와 answer가 null입니다. */
export type Question = {
  id: number;
  content: string | null;
  secret: boolean;
  author: string;
  createdAt: string;
  answered: boolean;
  answer: string | null;
  answeredAt: string | null;
  mine: boolean;
};

export type ProductQuestion = {
  question: Question;
  productId: number;
  brand: string;
  productName: string;
  onSale: boolean;
};

/** restockedAt이 null이면 아직 재고를 기다리는 중입니다. */
export type RestockAlert = {
  optionId: number;
  product: Product;
  size: string;
  stock: number;
  restockedAt: string | null;
  read: boolean;
};

/** 쿠폰까지 써서 하나를 살 때의 가격. received가 false면 쿠폰부터 받아야 합니다. */
export type BestPrice = { price: number; couponName: string | null; received: boolean };

/** price는 지금 가격입니다. reachedAt과 reachedPrice가 null이면 아직 기다리는 중입니다. */
export type PriceAlert = {
  optionId: number;
  product: Product;
  size: string;
  stock: number;
  targetPrice: number;
  price: BestPrice;
  reachedAt: string | null;
  reachedPrice: number | null;
  read: boolean;
};

export type Coupon = {
  id: number;
  name: string;
  discountType: "FIXED" | "PERCENT";
  discountValue: number;
  minOrderPrice: number;
  maxDiscountPrice: number | null;
  expiresAt: string;
  /** BRONZE면 모든 회원이 받을 수 있습니다. */
  minGrade: MemberGrade;
  minGradeLabel: string;
};

export type AvailableCoupon = { coupon: Coupon; soldOut: boolean; received: boolean; locked: boolean };

export type MyCoupon = { id: number; coupon: Coupon; used: boolean; expired: boolean };

export const POINT_TYPE = {
  ORDER_REWARD: "구매 적립",
  ORDER_REVOKE: "반품으로 구매 적립 취소",
  ORDER_USE: "주문에 사용",
  ORDER_REFUND: "취소·반품으로 돌려받음",
  REVIEW_REWARD: "리뷰 적립",
  REVIEW_REVOKE: "리뷰 적립 취소",
} as const;

export type PointHistory = {
  id: number;
  type: keyof typeof POINT_TYPE;
  amount: number;
  orderId: number | null;
  productId: number | null;
  /** false면 상품 화면이 없습니다. */
  productOnSale: boolean;
  createdAt: string;
};

/** 이미 쓴 적립금이 반품으로 취소되면 balance가 음수일 수 있습니다. */
export type Points = { balance: number; rewardPercent: number; reviewReward: number; history: Page<PointHistory> };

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

export const PRODUCT_APPROVAL = { PENDING: "승인 대기", APPROVED: "승인됨", REJECTED: "승인 거절" } as const;
export type ProductApproval = keyof typeof PRODUCT_APPROVAL;

/** 관리 화면의 타임세일. active와 ended가 둘 다 false면 아직 시작하지 않았습니다. */
export type AdminTimeSale = {
  discountRate: number;
  price: number;
  startsAt: string;
  endsAt: string;
  active: boolean;
  ended: boolean;
};

export const timeSaleStatus = (sale: AdminTimeSale) => (sale.active ? "진행 중" : sale.ended ? "끝남" : "예정");

/** 승인받지 않은 상품은 onSale이 늘 false입니다. */
export type AdminProduct = {
  product: Product;
  onSale: boolean;
  approval: ProductApproval;
  totalStock: number;
  timeSale: AdminTimeSale | null;
};

export type AdminProductDetail = ProductDetail & {
  /** 타임세일이 아닐 때의 할인율. product.discountRate는 세일 중이면 세일 할인율입니다. */
  regularDiscountRate: number;
  timeSale: AdminTimeSale | null;
  onSale: boolean;
  approval: ProductApproval;
  /** 승인을 거절한 이유 */
  rejectReason: string | null;
};

export type AdminCoupon = { coupon: Coupon; totalQuantity: number; issuedQuantity: number; expired: boolean };

export type DailySales = { date: string; netSales: number; orderCount: number };

/** productAmount - couponDiscount - usedPoints = paid, paid - refunded = netSales. 취소한 주문은 canceled 값에만 들어갑니다. */
export type SalesReport = {
  from: string;
  to: string;
  summary: {
    productAmount: number;
    couponDiscount: number;
    usedPoints: number;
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

/** sales - refunded - commission = payout. sales는 쿠폰 할인과 적립금을 빼기 전 판매가 합계입니다. */
export type SettlementAmount = {
  orderCount: number;
  sales: number;
  refunded: number;
  commission: number;
  payout: number;
};

/** month는 YYYY-MM이고, closed가 false면 아직 끝나지 않은 달입니다. */
export type MonthlySettlement = {
  month: string;
  closed: boolean;
  total: SettlementAmount;
  brands: { brandId: number; brand: string; amount: SettlementAmount }[];
};

/** commissionRate는 지금 수수료율이고 lines의 것은 주문할 때의 수수료율입니다. pending은 아직 확정하지 않은 모든 주문입니다. */
export type BrandSettlement = {
  month: string;
  closed: boolean;
  brand: string;
  commissionRate: number;
  amount: SettlementAmount;
  pending: SettlementAmount;
  lines: Page<{
    orderId: number;
    confirmedAt: string;
    commissionRate: number;
    sales: number;
    refunded: number;
    commission: number;
    payout: number;
  }>;
};

export type StockGroup = {
  total: number;
  options: { productId: number; brand: string; name: string; size: string; stock: number }[];
};

export type StockReport = { lowStockLimit: number; low: StockGroup; soldOut: StockGroup };

export type MailStatus = "PENDING" | "SENT" | "FAILED";

export const MAIL_STATUS: Record<MailStatus, string> = {
  FAILED: "실패",
  PENDING: "대기",
  SENT: "보냄",
};

/** nextAttemptAt은 대기 중일 때만, sentAt은 보냈을 때만 있습니다. */
export type Mail = {
  id: number;
  recipient: string;
  subject: string;
  status: MailStatus;
  attempts: number;
  nextAttemptAt: string | null;
  lastError: string | null;
  createdAt: string;
  sentAt: string | null;
};
