"use client";

import { useState } from "react";
import { BrandSettlementView } from "@/app/admin/settlements/brand-settlement";
import { MonthPicker, thisMonth } from "@/app/admin/settlements/month-picker";

export function PartnerSettlement() {
  const [month, setMonth] = useState(thisMonth);
  return (
    <>
      <h1 className="font-display text-4xl font-bold">정산</h1>
      <MonthPicker month={month} onChange={setMonth} />
      <BrandSettlementView path="/api/partner/settlements" month={month} />
    </>
  );
}
