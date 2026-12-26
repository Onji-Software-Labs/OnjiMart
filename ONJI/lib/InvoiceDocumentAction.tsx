import React, { useState } from "react";
import { Platform, Text, TouchableOpacity, View } from "react-native";
import { Feather } from "@expo/vector-icons";
import { printToFileAsync } from "expo-print";
import { isAvailableAsync, shareAsync } from "expo-sharing";
import type { InvoiceDetailsResponse } from "./api/invoice";
import { invoiceDocument } from "./invoiceDocument";

export function InvoiceDocumentAction({ invoice, retailerName }: {
  invoice: InvoiceDetailsResponse;
  retailerName?: string;
}) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function openPdf() {
    if (busy) return;
    setError(null);
    setBusy(true);
    try {
      const html = invoiceDocument(invoice, retailerName);
      if (Platform.OS === "web") {
        const preview = window.open("", "_blank");
        if (!preview) throw new Error("Allow pop-ups to open the invoice print preview.");
        preview.opener = null;
        preview.document.open();
        preview.document.write(html);
        preview.document.close();
        preview.focus();
        preview.print();
      } else {
        if (!(await isAvailableAsync())) {
          throw new Error("This device does not support saving or sharing files.");
        }
        const { uri } = await printToFileAsync({ html });
        await shareAsync(uri, { mimeType: "application/pdf", UTI: "com.adobe.pdf", dialogTitle: "Save or share invoice" });
      }
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Couldn't open the invoice. Try again.");
    } finally {
      setBusy(false);
    }
  }

  return <View style={{ marginTop: 16 }}>
    <TouchableOpacity accessibilityRole="button" onPress={openPdf} disabled={busy}
      style={{ backgroundColor: "#2E7D32", padding: 12, borderRadius: 8, flexDirection: "row", alignItems: "center", justifyContent: "center", gap: 8 }}>
      <Feather name="file-text" size={16} color="white" />
      <Text style={{ color: "white", fontWeight: "600" }}>
        {busy ? "Preparing invoice..." : Platform.OS === "web" ? "Print / save as PDF" : "Save or share invoice PDF"}
      </Text>
    </TouchableOpacity>
    {error ? <Text accessibilityRole="alert" style={{ color: "#A12420", marginTop: 6 }}>{error}</Text> : null}
  </View>;
}
