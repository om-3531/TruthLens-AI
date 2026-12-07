import React, { useEffect, useState } from 'react';
import { useAuth } from '@/context/auth-context';
import { api, ApiError } from '@/lib/api';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Badge } from '@/components/ui/badge';

export function ProfilePage() {
  const { user, refreshUser, logout } = useAuth();
  const [fullName, setFullName] = useState(user?.fullName || '');
  const [preferredLanguage, setPreferredLanguage] = useState<'en' | 'hi' | 'mr'>(
    user?.preferredLanguage || 'en'
  );
  const [profileStatus, setProfileStatus] = useState<string | null>(null);
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [passwordStatus, setPasswordStatus] = useState<string | null>(null);

  useEffect(() => {
    if (user) {
      setFullName(user.fullName);
      setPreferredLanguage(user.preferredLanguage);
    }
  }, [user]);

  if (!user) {
    return (
      <Card className="max-w-xl">
        <CardHeader>
          <h1 className="text-xl font-semibold">Profile</h1>
          <CardDescription>Sign in to view and manage your account settings.</CardDescription>
        </CardHeader>
      </Card>
    );
  }

  async function handleProfileSave(e: React.FormEvent) {
    e.preventDefault();
    setProfileStatus(null);
    if (fullName.trim().length < 2 || fullName.trim().length > 120) {
      setProfileStatus('Full name must be between 2 and 120 characters.');
      return;
    }
    try {
      await api.updateProfile({ fullName: fullName.trim(), preferredLanguage });
      await refreshUser();
      setProfileStatus('Profile saved.');
    } catch (err) {
      setProfileStatus(err instanceof ApiError ? err.message : 'Failed to update profile.');
    }
  }

  async function handlePasswordSave(e: React.FormEvent) {
    e.preventDefault();
    setPasswordStatus(null);
    try {
      await api.changePassword({ currentPassword, newPassword });
      setCurrentPassword('');
      setNewPassword('');
      await logout().catch(() => undefined);
      setPasswordStatus('Password updated. Please sign in again.');
    } catch (err) {
      setPasswordStatus(err instanceof ApiError ? err.message : 'Failed to change password.');
    }
  }

  return (
    <div className="space-y-6 max-w-3xl">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">User Profile</h1>
          <p className="text-sm text-muted-foreground">
            @{user.username} · {user.email}
          </p>
        </div>
        <div className="flex gap-2">
          {user.roles.map((r) => (
            <Badge key={r}>{r}</Badge>
          ))}
        </div>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Profile Details</CardTitle>
        </CardHeader>
        <CardContent>
          <form onSubmit={handleProfileSave} className="space-y-4">
            <div className="space-y-1.5">
              <Label htmlFor="prof-fullname">Full name</Label>
              <Input
                id="prof-fullname"
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                minLength={2}
                maxLength={120}
                required
              />
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="prof-lang">Preferred language</Label>
              <select
                id="prof-lang"
                value={preferredLanguage}
                onChange={(e) => setPreferredLanguage(e.target.value as 'en' | 'hi' | 'mr')}
                className="flex min-h-11 w-full rounded-md border border-input bg-background px-3 py-2 text-base"
              >
                <option value="en">English</option>
                <option value="hi">Hindi</option>
                <option value="mr">Marathi</option>
              </select>
            </div>
            {profileStatus && (
              <p role="status" className="text-sm text-muted-foreground">
                {profileStatus}
              </p>
            )}
            <Button type="submit">Save changes</Button>
          </form>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>Change Password</CardTitle>
          <CardDescription>Changing your password revokes all existing refresh tokens.</CardDescription>
        </CardHeader>
        <CardContent>
          <form onSubmit={handlePasswordSave} className="space-y-4">
            <div className="space-y-1.5">
              <Label htmlFor="curr-pwd">Current password</Label>
              <Input
                id="curr-pwd"
                type="password"
                autoComplete="current-password"
                value={currentPassword}
                onChange={(e) => setCurrentPassword(e.target.value)}
                required
              />
            </div>
            <div className="space-y-1.5">
              <Label htmlFor="new-pwd">New password (min 8 chars)</Label>
              <Input
                id="new-pwd"
                type="password"
                autoComplete="new-password"
                minLength={8}
                maxLength={128}
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                required
              />
            </div>
            {passwordStatus && (
              <p role="status" className="text-sm text-muted-foreground">
                {passwordStatus}
              </p>
            )}
            <Button type="submit" variant="outline">
              Update password
            </Button>
          </form>
        </CardContent>
      </Card>
    </div>
  );
}

