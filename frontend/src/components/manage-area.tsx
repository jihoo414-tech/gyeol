"use client";

import { createContext, useContext, type ReactNode } from "react";

export type ManageArea = "/admin" | "/partner";

const ManageAreaContext = createContext<ManageArea>("/admin");

/** 관리자와 브랜드 담당자가 같은 관리 화면을 씁니다. 화면과 API 주소는 앞부분만 다릅니다. */
export function ManageAreaProvider({ area, children }: { area: ManageArea; children: ReactNode }) {
  return <ManageAreaContext value={area}>{children}</ManageAreaContext>;
}

export const useManageArea = () => useContext(ManageAreaContext);
