import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Eye, EyeOff, ShieldCheck } from 'lucide-react';
import { useAuth } from '@/context/auth-context';
import { ApiError } from '@/lib/api';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';

export function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();

  const [fullName, setFullName] = useState('');
  const [username, setUsername] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [preferredLanguage, setPreferredLanguage] = useState<'en' | 'hi' | 'mr'>('en');
  const [showPassword, setShowPassword] = useState(false);
  const [touched, setTouched] = useState<Record<string, boolean>>({});
  const [submitting, setSubmitting] = useState(false);
  const [serverError, setServerError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const errors = {
    fullName:
      touched.fullName && fullName.trim().length < 2
        ? 'Full name must be at least 2 characters.'
        : fieldErrors.fullName,
    username:
      touched.username && !/^[a-zA-Z0-9_.-]{3,50}$/.test(username.trim())
        ? 'Username must be 3–50 characters (letters, numbers, _, ., -).'
        : fieldErrors.username,
    email:
      touched.email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())
        ? 'Enter a valid email address.'
        : fieldErrors.email,
    password:
      touched.password && password.length < 8
        ? 'Password must be at least 8 characters.'
        : fieldErrors.password,
  };

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setTouched({ fullName: true, username: true, email: true, password: true });
    setServerError(null);
    setFieldErrors({});

    if (
      fullName.trim().length < 2 ||
      !/^[a-zA-Z0-9_.-]{3,50}$/.test(username.trim()) ||
      !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim()) ||
      password.length < 8
    ) {
      return;
    }

    setSubmitting(true);
    try {
      await register({
        fullName: fullName.trim(),
        username: username.trim(),
        email: email.trim(),
        password,
        preferredLanguage,
      });
      navigate('/dashboard');
    } catch (err) {
      if (err instanceof ApiError) {
        setServerError(err.message);
        if (err.fieldErrors) setFieldErrors(err.fieldErrors);
      } else {
        setServerError('Unable to create account. Verify the backend API is running.');
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="min-h-screen flex items-center justify-center bg-background px-4 py-10">
      <div className="w-full max-w-md space-y-6">
        <div className="text-center">
          <Link to="/" className="inline-flex items-center gap-2 font-semibold text-xl">
            <ShieldCheck className="h-6 w-6 text-primary" aria-hidden="true" />
            <span>TruthLens AI</span>
          </Link>
        </div>

        <Card>
          <CardHeader>
            <h1 className="text-2xl font-semibold tracking-tight">Create account</h1>
            <CardDescription>Start verifying news articles with traceable citations.</CardDescription>
          </CardHeader>
          <CardContent>
            <form method="POST" onSubmit={handleSubmit} noValidate className="space-y-4">
              {serverError && (
                <div
                  role="alert"
                  className="rounded-md border border-destructive/40 bg-destructive/10 px-3 py-2 text-sm text-destructive"
                >
                  {serverError}
                </div>
              )}

              <div className="space-y-1.5">
                <Label htmlFor="reg-fullname">Full name</Label>
                <Input
                  id="reg-fullname"
                  name="fullName"
                  autoComplete="name"
                  required
                  value={fullName}
                  aria-invalid={Boolean(errors.fullName)}
                  aria-describedby={errors.fullName ? 'reg-fullname-err' : undefined}
                  onChange={(e) => setFullName(e.target.value)}
                  onBlur={() => setTouched((t) => ({ ...t, fullName: true }))}
                />
                {errors.fullName && (
                  <p id="reg-fullname-err" className="text-xs text-destructive">
                    {errors.fullName}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="reg-username">Username</Label>
                <p id="reg-username-hint" className="text-xs text-muted-foreground">
                  3–50 characters using letters, numbers, underscores, dots, or hyphens.
                </p>
                <Input
                  id="reg-username"
                  name="username"
                  autoComplete="username"
                  autoCorrect="off"
                  autoCapitalize="none"
                  spellCheck={false}
                  required
                  value={username}
                  aria-invalid={Boolean(errors.username)}
                  aria-describedby={
                    errors.username ? 'reg-username-hint reg-username-err' : 'reg-username-hint'
                  }
                  onChange={(e) => setUsername(e.target.value)}
                  onBlur={() => setTouched((t) => ({ ...t, username: true }))}
                />
                {errors.username && (
                  <p id="reg-username-err" className="text-xs text-destructive">
                    {errors.username}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="reg-email">Email</Label>
                <Input
                  id="reg-email"
                  name="email"
                  type="email"
                  autoComplete="email"
                  autoCorrect="off"
                  autoCapitalize="none"
                  spellCheck={false}
                  required
                  value={email}
                  aria-invalid={Boolean(errors.email)}
                  aria-describedby={errors.email ? 'reg-email-err' : undefined}
                  onChange={(e) => setEmail(e.target.value)}
                  onBlur={() => setTouched((t) => ({ ...t, email: true }))}
                />
                {errors.email && (
                  <p id="reg-email-err" className="text-xs text-destructive">
                    {errors.email}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <div className="flex items-center justify-between">
                  <Label htmlFor="reg-password">Password</Label>
                  <button
                    type="button"
                    aria-pressed={showPassword}
                    aria-label={showPassword ? 'Hide password' : 'Show password'}
                    onClick={() => setShowPassword((v) => !v)}
                    className="inline-flex items-center gap-1 text-xs text-muted-foreground hover:text-foreground px-1"
                  >
                    {showPassword ? (
                      <>
                        <EyeOff className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>Hide</span>
                      </>
                    ) : (
                      <>
                        <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>Show</span>
                      </>
                    )}
                  </button>
                </div>
                <p id="reg-password-hint" className="text-xs text-muted-foreground">
                  Minimum 8 characters.
                </p>
                <Input
                  id="reg-password"
                  name="password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="new-password"
                  minLength={8}
                  required
                  value={password}
                  aria-invalid={Boolean(errors.password)}
                  aria-describedby={
                    errors.password ? 'reg-password-hint reg-password-err' : 'reg-password-hint'
                  }
                  onChange={(e) => setPassword(e.target.value)}
                  onBlur={() => setTouched((t) => ({ ...t, password: true }))}
                />
                {errors.password && (
                  <p id="reg-password-err" className="text-xs text-destructive">
                    {errors.password}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="reg-lang">Preferred report language</Label>
                <select
                  id="reg-lang"
                  name="preferredLanguage"
                  value={preferredLanguage}
                  onChange={(e) => setPreferredLanguage(e.target.value as 'en' | 'hi' | 'mr')}
                  className="flex min-h-11 w-full rounded-md border border-input bg-background px-3 py-2 text-base"
                >
                  <option value="en">English</option>
                  <option value="hi">Hindi (हिन्दी)</option>
                  <option value="mr">Marathi (मराठी)</option>
                </select>
              </div>

              <Button type="submit" className="w-full" disabled={submitting}>
                {submitting ? 'Creating account...' : 'Create account'}
              </Button>
            </form>

            <p className="mt-4 text-center text-sm text-muted-foreground">
              Already have an account?{' '}
              <Link to="/login" className="font-medium text-primary hover:underline">
                Sign in
              </Link>
            </p>
          </CardContent>
        </Card>
      </div>
    </div>
  );
}

