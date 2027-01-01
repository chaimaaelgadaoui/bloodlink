import { describe, expect, it } from "vitest";
import { couleurSure, identifiantSur } from "./css-safe";

describe("couleurSure", () => {
  it.each(["#e11d48", "rgb(10, 20, 30)", "hsl(var(--primary))", "var(--chart-1)", "red"])(
    "accepte %s",
    (v) => expect(couleurSure(v)).toBeTruthy(),
  );

  it.each([
    "red; } body { display:none",
    "</style><script>alert(1)</script>",
    "url(https://evil.test/x.png)",
    "expression(alert(1))",
    "@import 'x'",
    'red" onload="x',
    "a".repeat(200),
  ])("rejette %s", (v) => expect(couleurSure(v)).toBeFalsy());
});

describe("identifiantSur", () => {
  it("accepte un identifiant simple", () => expect(identifiantSur("chart-abc_1")).toBeTruthy());
  it.each(["a b", "a{}", "a;b", "<x>", ""])("rejette %j", (v) =>
    expect(identifiantSur(v)).toBeFalsy(),
  );
});
