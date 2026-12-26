import type { Metadata } from "next";
import { AddressBook } from "./address-book";

export const metadata: Metadata = { title: "배송지 관리" };

export default function AddressesPage() {
  return (
    <div className="mx-auto max-w-3xl px-4 pt-12">
      <h1 className="font-display text-4xl font-bold">배송지 관리</h1>
      <AddressBook />
    </div>
  );
}
