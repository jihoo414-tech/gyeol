import { ApiError } from "./client-api";

const MAX_SIDE = 1600;

/**
 * 올리기 전에 사진을 긴 변 1600px 이하의 JPEG로 줄입니다.
 * 다시 그리면서 휴대폰 사진에 들어 있는 촬영 위치 같은 정보도 빠집니다.
 */
export async function shrinkPhoto(file: File): Promise<Blob> {
  let bitmap: ImageBitmap;
  try {
    bitmap = await createImageBitmap(file);
  } catch {
    throw new ApiError(0, `${file.name} 파일을 사진으로 열 수 없습니다. JPG, PNG, WebP 사진을 골라 주세요.`);
  }
  const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.max(1, Math.round(bitmap.width * scale));
  canvas.height = Math.max(1, Math.round(bitmap.height * scale));
  const context = canvas.getContext("2d");
  if (!context) throw new ApiError(0, "이 브라우저에서는 사진을 줄일 수 없습니다.");
  // JPEG에는 투명이 없어 그대로 두면 검게 나옵니다.
  context.fillStyle = "#fff";
  context.fillRect(0, 0, canvas.width, canvas.height);
  context.imageSmoothingQuality = "high";
  context.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  bitmap.close();
  const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, "image/jpeg", 0.85));
  if (!blob) throw new ApiError(0, `${file.name} 사진을 줄이지 못했습니다.`);
  return blob;
}

/** 줄인 사진을 서버가 받는 모양(multipart의 file)으로 담습니다. */
export async function photoForm(file: File) {
  const form = new FormData();
  form.append("file", await shrinkPhoto(file), "photo.jpg");
  return form;
}
