"use client";

import {
  ArrowRight,
  CircleAlert,
  Compass,
  Eye,
  EyeOff,
  LoaderCircle,
  ShieldCheck,
  User,
  X,
} from "lucide-react";
import { useState, type RefObject } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { AuthApiError, getCurrentAdmin, loginAdmin } from "@/lib/auth-api";

import { zodResolver } from "@hookform/resolvers/zod";
import { useForm } from "react-hook-form";
import { z } from "zod";
const loginSchema = z.object({
  username: z.string().trim().min(1, "请输入用户名"),
  password: z.string().min(1, "请输入密码"),
});

type LoginFormValues = z.infer<typeof loginSchema>;

type LoginDialogProps = {
  dialogRef: RefObject<HTMLDialogElement | null>;
  onLoginSuccess?: (admin: { username: string }) => void;
};

const roleDescriptions = [
  {
    icon: Compass,
    title: "访客",
    description: "浏览公开内容，作品详情需登录查看",
  },
  {
    icon: User,
    title: "用户",
    description: "查看完整项目经历，获取更多资源",
  },
  {
    icon: ShieldCheck,
    title: "管理员",
    description: "管理作品与站点内容",
  },
] as const;

export function LoginDialog({ dialogRef, onLoginSuccess }: LoginDialogProps) {
  const [showPassword, setShowPassword] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    reset,
    resetField,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { username: "", password: "" },
  });

  function handleDialogClose() {
    reset();
    setShowPassword(false);
    setSubmitError(null);
  }

  async function onSubmit(values: LoginFormValues) {
    setSubmitError(null);
    try {
      await loginAdmin(values.username, values.password);
      const admin = await getCurrentAdmin();
      if (!admin) {
        setSubmitError("登录状态确认失败，请重新登录");
        return;
      }
      onLoginSuccess?.(admin);
      dialogRef.current?.close();
    } catch (error) {
      resetField("password");
      setShowPassword(false);
      setSubmitError(error instanceof AuthApiError ? error.message : "登录失败，请稍后重试");
    }
  }

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby="login-title"
      aria-describedby="login-description"
      onClose={handleDialogClose}
      onCancel={(event) => {
        if (isSubmitting) event.preventDefault();
      }}
      className="m-auto w-[calc(100%-2rem)] max-w-sm overflow-hidden rounded-2xl border border-border bg-card p-0 text-card-foreground shadow-2xl backdrop:bg-black/50 backdrop:backdrop-blur-[2px] md:max-w-3xl"
    >
      <div className="relative md:grid md:grid-cols-[1.05fr_1fr]">
        <button
          type="button"
          aria-label="关闭"
          onClick={() => dialogRef.current?.close()}
          className="absolute top-3 right-3 z-10 inline-flex size-9 cursor-pointer items-center justify-center rounded-lg text-brand-foreground transition hover:bg-white/10 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring md:text-muted-foreground md:hover:bg-accent md:hover:text-foreground"
        >
          <X aria-hidden="true" className="size-4" />
        </button>

        {/* 左栏品牌区（F1-6c 填充） */}
        <div className="relative overflow-hidden bg-linear-to-br from-brand-from to-brand-to px-6 pt-6 pb-5 text-brand-foreground md:flex md:flex-col md:p-8 dark:border-b dark:border-white/10 md:dark:border-r md:dark:border-b-0">
          <div
            aria-hidden="true"
            className="login-brand-ring pointer-events-none absolute -top-16 -right-16 size-56 md:top-auto md:-right-28 md:-bottom-28 md:size-96"
          />
          <div className="hidden text-[1.4rem] leading-none font-extrabold tracking-[-0.075em] md:block">
            JX<span className="opacity-60">.</span>
          </div>
          <div className="relative md:mt-auto md:pt-10">
            <p className="text-xs opacity-75 md:text-sm">你好，欢迎来访</p>
            <p className="mt-1 text-2xl font-extrabold tracking-[-0.06em] md:text-4xl">
              JX-PSite<span className="opacity-60">.</span>
            </p>
            <p className="mt-1 text-xs opacity-75 md:mt-2 md:text-sm md:opacity-80">
              分享项目、开发记录与实用资源。
            </p>
          </div>
          <ul className="relative mt-8 hidden gap-2.5 md:grid">
            {roleDescriptions.map(({ icon: Icon, title, description }) => (
              <li
                key={title}
                className="flex items-center gap-3 rounded-lg bg-white/[0.07] px-3 py-2.5 ring-1 ring-white/10"
              >
                <span className="inline-flex size-8 shrink-0 items-center justify-center rounded-md bg-white/10">
                  <Icon aria-hidden="true" className="size-4" />
                </span>
                <span className="min-w-0">
                  <span className="block text-sm font-medium">{title}</span>
                  <span className="block text-xs opacity-70">{description}</span>
                </span>
              </li>
            ))}
          </ul>
        </div>

        {/* 右栏表单区（F1-6d / F1-6e 填充） */}
        <div className="flex flex-col justify-center p-6 md:p-8">
          <h2 id="login-title" className="text-xl font-semibold">
            登录账号
          </h2>
          <p id="login-description" className="mt-1.5 text-sm text-muted-foreground">
            登录后可查看完整项目经历与更多资源
          </p>

          <form
            onSubmit={(event) => {
              void handleSubmit(onSubmit)(event);
            }}
            noValidate
            className="mt-6 grid gap-4"
          >
            {/* F1-7 接入：登录失败顶部错误提示条 */}
            {submitError && (
              <div
                role="alert"
                className="flex items-start gap-2 rounded-lg border border-destructive/35 bg-destructive/10 px-3 py-2.5 text-sm text-destructive"
              >
                <CircleAlert aria-hidden="true" className="mt-0.5 size-4 shrink-0" />
                <span>{submitError}</span>
              </div>
            )}

            <div className="grid gap-1.5">
              <label htmlFor="login-username" className="text-sm font-medium">
                用户名
              </label>
              <Input
                id="login-username"
                autoComplete="username"
                autoFocus
                disabled={isSubmitting}
                placeholder="请输入用户名"
                aria-invalid={errors.username ? true : undefined}
                aria-describedby={errors.username ? "login-username-error" : undefined}
                className="h-10 rounded-lg px-3"
                {...register("username")}
              />
              {errors.username && (
                <p id="login-username-error" role="alert" className="text-xs text-destructive">
                  {errors.username.message}
                </p>
              )}
            </div>

            <div className="grid gap-1.5">
              <label htmlFor="login-password" className="text-sm font-medium">
                密码
              </label>
              <div className="relative">
                <Input
                  id="login-password"
                  type={showPassword ? "text" : "password"}
                  autoComplete="current-password"
                  disabled={isSubmitting}
                  placeholder="请输入密码"
                  aria-invalid={errors.password ? true : undefined}
                  aria-describedby={errors.password ? "login-password-error" : undefined}
                  className="h-10 rounded-lg pr-10 pl-3"
                  {...register("password")}
                />
                <button
                  type="button"
                  aria-label={showPassword ? "隐藏密码" : "显示密码"}
                  aria-pressed={showPassword}
                  disabled={isSubmitting}
                  onClick={() => setShowPassword((prev) => !prev)}
                  className="absolute top-1/2 right-1 inline-flex size-8 -translate-y-1/2 cursor-pointer items-center justify-center rounded-md text-muted-foreground transition hover:bg-accent hover:text-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring disabled:pointer-events-none disabled:opacity-50"
                >
                  {showPassword ? (
                    <EyeOff aria-hidden="true" className="size-4" />
                  ) : (
                    <Eye aria-hidden="true" className="size-4" />
                  )}
                </button>
              </div>
              {errors.password && (
                <p id="login-password-error" role="alert" className="text-xs text-destructive">
                  {errors.password.message}
                </p>
              )}
            </div>

            {/* F1-7 接入：提交中禁用按钮并显示旋转图标 + "登录中…" */}
            <Button
              type="submit"
              disabled={isSubmitting}
              className="mt-1 h-10 w-full cursor-pointer rounded-lg text-sm"
            >
              {isSubmitting ? (
                <>
                  <LoaderCircle aria-hidden="true" className="size-4 animate-spin" />
                  登录中…
                </>
              ) : (
                "登录"
              )}
            </Button>
          </form>

          <div className="mt-5 flex items-center justify-between text-xs text-muted-foreground">
            <button
              type="button"
              onClick={() => dialogRef.current?.close()}
              disabled={isSubmitting}
              className="inline-flex cursor-pointer items-center gap-1 rounded py-0.5 transition hover:text-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring disabled:pointer-events-none disabled:opacity-50"
            >
              以访客身份继续
              <ArrowRight aria-hidden="true" className="size-3.5" />
            </button>
            <span className="select-none opacity-70">注册即将开放</span>
          </div>
        </div>
      </div>
    </dialog>
  );
}
