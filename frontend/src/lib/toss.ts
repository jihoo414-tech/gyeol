type PaymentRequest = {
  method: "CARD";
  amount: { currency: "KRW"; value: number };
  orderId: string;
  orderName: string;
  successUrl: string;
  failUrl: string;
};

declare global {
  interface Window {
    TossPayments?: (clientKey: string) => {
      payment: (options: { customerKey: string }) => { requestPayment: (request: PaymentRequest) => Promise<void> };
    };
  }
}

const SDK_URL = "https://js.tosspayments.com/v2/standard";

let loading: Promise<void> | undefined;

/** 결제할 때만 내려받습니다. 실패하면 다음에 다시 시도합니다. */
function loadSdk() {
  loading ??= new Promise<void>((resolve, reject) => {
    const script = document.createElement("script");
    script.src = SDK_URL;
    script.onload = () => resolve();
    script.onerror = () => {
      loading = undefined;
      script.remove();
      reject(new Error("토스페이먼츠 SDK를 내려받지 못했습니다."));
    };
    document.head.append(script);
  });
  return loading;
}

/**
 * 토스페이먼츠 결제창을 엽니다. 손님이 인증을 마치거나 실패하면 /payments 아래 화면으로 옮겨 갑니다.
 * 결제창을 그냥 닫으면 옮겨 가지 않고 오류를 던집니다.
 */
export async function openPaymentWindow(
  clientKey: string,
  { orderUid, orderName, amount }: { orderUid: string; orderName: string; amount: number },
) {
  await loadSdk();
  // 카드를 저장하지 않으므로 토스에 회원을 구분할 값을 보내지 않습니다.
  await window.TossPayments!(clientKey)
    .payment({ customerKey: "ANONYMOUS" })
    .requestPayment({
      method: "CARD",
      amount: { currency: "KRW", value: amount },
      orderId: orderUid,
      orderName: orderName.slice(0, 100),
      successUrl: `${window.location.origin}/payments/success`,
      failUrl: `${window.location.origin}/payments/fail`,
    });
}

/** 손님이 스스로 그만둔 것인지. 결제창을 닫으면 앞의 코드가, 결제창에서 취소하면 뒤의 코드가 옵니다. */
export const isCanceled = (code: unknown) => code === "USER_CANCEL" || code === "PAY_PROCESS_CANCELED";
