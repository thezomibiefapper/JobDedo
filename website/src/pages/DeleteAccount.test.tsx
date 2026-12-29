import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

async function mount() {
  vi.resetModules();
  const { AppProvider } = await import("../lib/store");
  const { DeleteAccountPage } = await import("./Info");
  return render(
    <AppProvider>
      <DeleteAccountPage />
    </AppProvider>,
  );
}

beforeEach(() => {
  localStorage.clear();
  vi.stubGlobal(
    "fetch",
    vi.fn(() => Promise.reject(new Error("offline"))),
  );
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("Delete account page", () => {
  it("lists the in-app, email and browser deletion options", async () => {
    await mount();
    expect(screen.getByText(/Option 1: Delete immediately inside the Android app/i)).toBeTruthy();
    expect(screen.getByText(/Option 2: Request deletion via email/i)).toBeTruthy();
    expect(screen.getByText(/Option 3: Delete everything the website keeps/i)).toBeTruthy();
    expect(screen.getByRole("link", { name: /Email deletion request/i })).toBeTruthy();
  });

  it("asks for confirmation before clearing browser data and cancel keeps it", async () => {
    localStorage.setItem("jobalert_account_v1", JSON.stringify({ id: "x", name: "Test", email: "", picture: "", provider: "device", createdAt: "2026-12-01T00:00:00.000Z" }));
    await mount();
    fireEvent.click(screen.getByRole("button", { name: /Delete my data from this browser/i }));
    expect(screen.getByText(/This cannot be undone/i)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: /Cancel/i }));
    expect(screen.queryByText(/This cannot be undone/i)).toBeNull();
    expect(screen.getByRole("button", { name: /Delete my data from this browser/i })).toBeTruthy();
  });

  it("clears stored account and shows a confirmation after the second click", async () => {
    localStorage.setItem("jobalert_saved_v1", JSON.stringify(["a"]));
    await mount();
    fireEvent.click(screen.getByRole("button", { name: /Delete my data from this browser/i }));
    fireEvent.click(screen.getByRole("button", { name: /Yes, delete everything here/i }));
    expect(screen.getByRole("status").textContent).toMatch(/removed from this browser/i);
    const saved = localStorage.getItem("jobalert_saved_v1");
    expect(saved === null || saved === "[]").toBe(true);
  });
});
