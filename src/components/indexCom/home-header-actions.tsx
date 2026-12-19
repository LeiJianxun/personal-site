"use client";

import { LayoutDashboard, LoaderCircle, LogOut, Moon, ShieldCheck, Sun, X } from "lucide-react";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { AuthApiError, getCurrentAdmin, logoutAdmin } from "@/lib/auth-api";
import { themeStorageKey } from "@/lib/theme";
import { LoginDialog } from "./login-dialog";

const action =
  "inline-flex h-11 cursor-pointer items-center justify-center rounded-lg border border-border px-3 text-sm font-medium hover:bg-accent hover:text-accent-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary";

function toggleTheme() {
  const isDark = document.documentElement.classList.toggle("dark");

  try {
    localStorage.setItem(themeStorageKey, isDark ? "dark" : "light");
  } catch {
    // The theme can still be changed when storage is unavailable.
  }
}

export function HomeHeaderActions() {
  const loginDialog = useRef<HTMLDialogElement>(null);
  const [admin, setAdmin] = useState<{ username: string } | null>(null);
  const [isLoggingOut, setIsLoggingOut] = useState(false);
  const [authNotice, setAuthNotice] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;

    async function restoreAdmin() {
      try {
        const current = await getCurrentAdmin();
        if (!cancelled) setAdmin(current);
      } catch {
        // 首次加载遇网络或服务异常时保持访客态，不当作会话过期提示
      }
    }

    void restoreAdmin();
    return () => {
      cancelled = true;
    };
  }, []);

  const isAuthenticated = admin !== null;

  useEffect(() => {
    if (!isAuthenticated) return;
    let cancelled = false;
    let checking = false;

    async function verifyActiveSession() {
      if (checking || document.visibilityState === "hidden") return;
      checking = true;
      try {
        const current = await getCurrentAdmin();
        if (cancelled) return;
        if (!current) {
          setAdmin(null);
          setAuthNotice("登录已过期，请重新登录");
        } else {
          setAdmin((prev) => (prev?.username === current.username ? prev : current));
        }
      } catch (error) {
        if (cancelled) return;
        if (error instanceof AuthApiError && error.kind === "forbidden") {
          setAdmin(null);
          setAuthNotice(error.message);
        }
        // 网络或服务端临时异常不清除登录态，不当作会话过期处理
      } finally {
        checking = false;
      }
    }

    function onWindowResume() {
      void verifyActiveSession();
    }

    window.addEventListener("focus", onWindowResume);
    document.addEventListener("visibilitychange", onWindowResume);
    return () => {
      cancelled = true;
      window.removeEventListener("focus", onWindowResume);
      document.removeEventListener("visibilitychange", onWindowResume);
    };
  }, [isAuthenticated]);

  async function handleLogout() {
    if (isLoggingOut) return;
    setIsLoggingOut(true);
    setAuthNotice(null);
    try {
      await logoutAdmin();
      setAdmin(null);
    } catch (error) {
      setAuthNotice(error instanceof AuthApiError ? error.message : "退出登录失败，请稍后重试");
    } finally {
      setIsLoggingOut(false);
    }
  }

  return (
    <>
      <button
        type="button"
        className={`${action} gap-2 sm:w-11 sm:gap-0 sm:px-0 ${admin ? "col-span-2 sm:col-auto" : ""}`}
        onClick={toggleTheme}
      >
        <Moon aria-hidden="true" className="size-4 dark:hidden" />
        <Sun aria-hidden="true" className="hidden size-4 dark:block" />
        <span className="sm:sr-only dark:hidden">切换为深色模式</span>
        <span className="hidden sm:sr-only dark:block">切换为浅色模式</span>
      </button>

      {admin ? (
        <div className="col-span-2 flex flex-wrap items-center justify-between gap-2 sm:col-auto sm:flex-nowrap sm:justify-start">
          <span
            title={`当前登录：${admin.username}`}
            className="inline-flex h-11 items-center gap-2 rounded-lg border border-border bg-muted/40 px-3 text-sm font-medium"
          >
            <ShieldCheck aria-hidden="true" className="size-4 shrink-0 text-primary" />
            <span className="max-w-24 truncate sm:max-w-28">{admin.username}</span>
          </span>
          <div className="flex items-center gap-2">
            <Link href="/admin" prefetch={false} className={`${action} gap-1.5 whitespace-nowrap`}>
              <LayoutDashboard aria-hidden="true" className="size-4" />
              <span>管理后台</span>
            </Link>
            <button
              type="button"
              disabled={isLoggingOut}
              onClick={() => void handleLogout()}
              className={`${action} gap-1.5 whitespace-nowrap disabled:pointer-events-none disabled:opacity-50`}
            >
              {isLoggingOut ? (
                <LoaderCircle aria-hidden="true" className="size-4 animate-spin" />
              ) : (
                <LogOut aria-hidden="true" className="size-4" />
              )}
              <span>{isLoggingOut ? "退出中…" : "退出"}</span>
            </button>
          </div>
        </div>
      ) : (
        <button
          type="button"
          aria-haspopup="dialog"
          className={`${action} gap-2 whitespace-nowrap`}
          onClick={() => loginDialog.current?.showModal()}
        >
          登录
        </button>
      )}

      <LoginDialog
        dialogRef={loginDialog}
        onLoginSuccess={(loggedInAdmin) => {
          setAdmin(loggedInAdmin);
          setAuthNotice(null);
        }}
      />

      {authNotice &&
        createPortal(
          <div
            role="status"
            className="fixed top-20 right-4 left-4 z-40 mx-auto flex max-w-md items-center justify-between gap-3 rounded-xl border border-border bg-card px-4 py-3 text-sm text-card-foreground shadow-lg"
          >
            <span>{authNotice}</span>
            <div className="flex shrink-0 items-center gap-2">
              {!admin && (
                <button
                  type="button"
                  onClick={() => {
                    setAuthNotice(null);
                    loginDialog.current?.showModal();
                  }}
                  className="cursor-pointer font-medium text-primary hover:underline"
                >
                  重新登录
                </button>
              )}
              <button
                type="button"
                aria-label="关闭提示"
                onClick={() => setAuthNotice(null)}
                className="inline-flex size-7 cursor-pointer items-center justify-center rounded-md text-muted-foreground hover:bg-accent hover:text-foreground"
              >
                <X aria-hidden="true" className="size-4" />
              </button>
            </div>
          </div>,
          document.body,
        )}
    </>
  );
}
