"use client";

import { LoaderCircle, LogOut, ShieldCheck } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Button } from "@/components/ui/button";
import { AuthApiError, getCurrentAdmin, logoutAdmin } from "@/lib/auth-api";

type AdminViewState =
  | { phase: "loading" }
  | { phase: "authenticated"; username: string }
  | { phase: "unauthenticated" }
  | { phase: "error"; message: string };

export default function AdminPage() {
  const router = useRouter();
  const [view, setView] = useState<AdminViewState>({ phase: "loading" });
  const [isLoggingOut, setIsLoggingOut] = useState(false);
  const [logoutError, setLogoutError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;

    async function verifySession() {
      try {
        const admin = await getCurrentAdmin();
        if (cancelled) return;
        setView(
          admin
            ? { phase: "authenticated", username: admin.username }
            : { phase: "unauthenticated" },
        );
      } catch (error) {
        if (cancelled) return;
        setView({
          phase: "error",
          message: error instanceof AuthApiError ? error.message : "校验登录状态失败，请稍后重试",
        });
      }
    }

    void verifySession();
    return () => {
      cancelled = true;
    };
  }, []);

  async function handleRetry() {
    setView({ phase: "loading" });
    try {
      const admin = await getCurrentAdmin();
      setView(
        admin ? { phase: "authenticated", username: admin.username } : { phase: "unauthenticated" },
      );
    } catch (error) {
      setView({
        phase: "error",
        message: error instanceof AuthApiError ? error.message : "校验登录状态失败，请稍后重试",
      });
    }
  }

  async function handleLogout() {
    if (isLoggingOut) return;
    setIsLoggingOut(true);
    setLogoutError(null);
    try {
      await logoutAdmin();
      router.replace("/");
    } catch (error) {
      setLogoutError(error instanceof AuthApiError ? error.message : "退出登录失败，请稍后重试");
      setIsLoggingOut(false);
    }
  }

  return (
    <main className="mx-auto w-full max-w-3xl flex-1 px-5 py-10 sm:px-8 sm:py-14">
      <Link href="/" className="mb-6 inline-block text-sm font-medium text-primary hover:underline">
        ← 返回首页
      </Link>

      <section className="rounded-2xl border border-border bg-card p-6 text-card-foreground shadow-xs sm:p-8">
        {view.phase === "loading" && (
          <div className="flex items-center gap-2 text-sm text-foreground/80">
            <LoaderCircle aria-hidden="true" className="size-4 animate-spin" />
            <span>正在确认管理员身份…</span>
          </div>
        )}

        {view.phase === "authenticated" && (
          <div>
            <div className="flex flex-wrap items-center justify-between gap-4">
              <div>
                <div className="inline-flex items-center gap-2 text-sm font-medium text-primary">
                  <ShieldCheck aria-hidden="true" className="size-4" />
                  <span>当前管理员：{view.username}</span>
                </div>
                <h1 className="mt-2 text-2xl font-semibold tracking-tight sm:text-3xl">管理后台</h1>
              </div>
              <Button
                type="button"
                variant="outline"
                disabled={isLoggingOut}
                onClick={() => void handleLogout()}
                className="h-10 cursor-pointer px-4"
              >
                {isLoggingOut ? (
                  <LoaderCircle aria-hidden="true" className="size-4 animate-spin" />
                ) : (
                  <LogOut aria-hidden="true" className="size-4" />
                )}
                <span>{isLoggingOut ? "退出中…" : "退出登录"}</span>
              </Button>
            </div>

            {logoutError && (
              <p role="alert" className="mt-4 text-sm text-destructive">
                {logoutError}
              </p>
            )}

            <p className="mt-4 text-sm leading-relaxed text-foreground/80">
              管理员会话已确认。作品新建、编辑与发布功能将在 F2 阶段接入。
            </p>
          </div>
        )}

        {view.phase === "unauthenticated" && (
          <div>
            <h1 className="text-xl font-semibold">未登录或登录已过期</h1>
            <p className="mt-2 text-sm text-foreground/80">
              当前没有有效的管理员会话，请返回首页使用管理员账号重新登录。
            </p>
          </div>
        )}

        {view.phase === "error" && (
          <div>
            <h1 className="text-xl font-semibold">暂时无法确认登录状态</h1>
            <p role="alert" className="mt-2 text-sm text-destructive">
              {view.message}
            </p>
            <Button
              type="button"
              variant="outline"
              onClick={() => void handleRetry()}
              className="mt-4 h-10 cursor-pointer px-4"
            >
              重试
            </Button>
          </div>
        )}
      </section>
    </main>
  );
}
