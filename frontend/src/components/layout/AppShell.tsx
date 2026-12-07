import React, { useEffect, useRef, useState } from 'react';
import { Link, NavLink, Outlet, useLocation } from 'react-router-dom';
import {
  Bookmark,
  BookOpen,
  ChevronLeft,
  ChevronRight,
  FileSearch,
  History,
  LayoutDashboard,
  LogOut,
  Menu,
  Moon,
  Network,
  Settings,
  Shield,
  ShieldCheck,
  Sun,
  User,
  X,
} from 'lucide-react';
import { useAuth } from '@/context/auth-context';
import { useTheme } from '@/context/theme-context';
import { Button } from '@/components/ui/button';
import { cn } from '@/lib/utils';

interface NavItem {
  to: string;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
  adminOnly?: boolean;
}

const PRIMARY_NAV: NavItem[] = [
  { to: '/dashboard', label: 'Dashboard', icon: LayoutDashboard },
  { to: '/verify', label: 'Verify News', icon: FileSearch },
  { to: '/history', label: 'Analysis History', icon: History },
  { to: '/saved', label: 'Saved Reports', icon: Bookmark },
  { to: '/graph', label: 'Evidence Graph', icon: Network },
  { to: '/methodology', label: 'Methodology', icon: BookOpen },
  { to: '/profile', label: 'Profile', icon: User },
  { to: '/settings', label: 'Settings', icon: Settings },
  { to: '/admin', label: 'Admin', icon: Shield, adminOnly: true },
];

export function AppShell() {
  const { user, isAdmin, logout } = useAuth();
  const { resolvedTheme, toggleTheme } = useTheme();
  const [collapsed, setCollapsed] = useState(false);
  const drawerRef = useRef<HTMLDialogElement>(null);
  const location = useLocation();

  useEffect(() => {
    const dialog = drawerRef.current;
    if (dialog?.open) {
      dialog.close();
    }
  }, [location.pathname]);

  const openMobileDrawer = () => {
    drawerRef.current?.showModal();
  };

  const closeMobileDrawer = () => {
    drawerRef.current?.close();
  };

  const visibleItems = PRIMARY_NAV.filter((item) => !item.adminOnly || isAdmin);

  return (
    <div className="min-h-screen bg-background text-foreground flex">
      <a
        href="#main-content"
        className="visually-hidden focus:fixed focus:top-3 focus:left-3 focus:z-50 focus:rounded-md focus:bg-primary focus:px-4 focus:py-2 focus:text-primary-foreground"
      >
        Skip to main content
      </a>

      {/* Desktop Sidebar */}
      <aside
        className={cn(
          'hidden md:flex flex-col border-r bg-card transition-[width] duration-200',
          collapsed ? 'w-[72px]' : 'w-64'
        )}
      >
        <div className="flex h-16 items-center justify-between border-b px-4">
          <Link to="/" className="flex items-center gap-2.5 font-semibold tracking-tight">
            <ShieldCheck className="h-6 w-6 text-primary shrink-0" aria-hidden="true" />
            {!collapsed && <span>TruthLens AI</span>}
          </Link>
          <Button
            variant="ghost"
            size="icon"
            onClick={() => setCollapsed((v) => !v)}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            aria-expanded={!collapsed}
          >
            {collapsed ? (
              <ChevronRight className="h-4 w-4" aria-hidden="true" />
            ) : (
              <ChevronLeft className="h-4 w-4" aria-hidden="true" />
            )}
          </Button>
        </div>

        <nav aria-label="Primary" className="flex-1 space-y-1 p-3 overflow-y-auto">
          {visibleItems.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                className={({ isActive }) =>
                  cn(
                    'flex items-center gap-3 rounded-md px-3 py-2.5 text-sm font-medium transition-colors min-h-10',
                    isActive
                      ? 'bg-primary/10 text-primary'
                      : 'text-muted-foreground hover:bg-accent hover:text-foreground',
                    collapsed && 'justify-center px-2'
                  )
                }
              >
                <Icon className="h-4 w-4 shrink-0" aria-hidden="true" />
                {!collapsed && <span>{item.label}</span>}
                {collapsed && <span className="visually-hidden">{item.label}</span>}
              </NavLink>
            );
          })}
        </nav>

        <div className="border-t p-3 space-y-2">
          {user && !collapsed && (
            <div className="px-2 py-1 text-xs text-muted-foreground truncate">
              Signed in as <span className="font-medium text-foreground">{user.username}</span>
            </div>
          )}
          <div className={cn('flex items-center gap-2', collapsed ? 'flex-col' : 'justify-between')}>
            <Button
              variant="outline"
              size={collapsed ? 'icon' : 'sm'}
              onClick={toggleTheme}
              aria-label={`Switch to ${resolvedTheme === 'dark' ? 'light' : 'dark'} theme`}
            >
              {resolvedTheme === 'dark' ? (
                <Sun className="h-4 w-4" aria-hidden="true" />
              ) : (
                <Moon className="h-4 w-4" aria-hidden="true" />
              )}
              {!collapsed && <span>{resolvedTheme === 'dark' ? 'Light' : 'Dark'}</span>}
            </Button>

            {user ? (
              <Button
                variant="ghost"
                size={collapsed ? 'icon' : 'sm'}
                onClick={logout}
                aria-label="Log out"
              >
                <LogOut className="h-4 w-4" aria-hidden="true" />
                {!collapsed && <span>Log out</span>}
              </Button>
            ) : (
              <Link
                to="/login"
                className="text-sm font-medium text-primary hover:underline px-2 py-1"
              >
                Sign in
              </Link>
            )}
          </div>
        </div>
      </aside>

      {/* Mobile Native Modal Drawer */}
      <dialog
        ref={drawerRef}
        aria-label="Navigation menu"
        onClick={(e) => {
          if (e.target === drawerRef.current) closeMobileDrawer();
        }}
        className="m-0 h-full max-h-none w-72 max-w-[85vw] bg-card text-foreground p-0 border-r backdrop:bg-black/50"
      >
        <div className="flex h-16 items-center justify-between border-b px-4">
          <Link to="/" className="flex items-center gap-2 font-semibold">
            <ShieldCheck className="h-5 w-5 text-primary" aria-hidden="true" />
            <span>TruthLens AI</span>
          </Link>
          <Button variant="ghost" size="icon" onClick={closeMobileDrawer} aria-label="Close menu" autoFocus>
            <X className="h-4 w-4" aria-hidden="true" />
          </Button>
        </div>
        <nav aria-label="Mobile" className="p-3 space-y-1">
          {visibleItems.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                className={({ isActive }) =>
                  cn(
                    'flex items-center gap-3 rounded-md px-3 py-2.5 text-sm font-medium min-h-11',
                    isActive
                      ? 'bg-primary/10 text-primary'
                      : 'text-muted-foreground hover:bg-accent hover:text-foreground'
                  )
                }
              >
                <Icon className="h-4 w-4" aria-hidden="true" />
                <span>{item.label}</span>
              </NavLink>
            );
          })}
        </nav>
        <div className="border-t p-3">
          {user ? <Button variant="ghost" onClick={() => { closeMobileDrawer(); void logout(); }}><LogOut className="h-4 w-4" aria-hidden="true"/> Log out</Button> : <Link to="/login" onClick={closeMobileDrawer} className="text-sm text-primary underline">Sign in</Link>}
        </div>
      </dialog>

      {/* Main Content Area */}
      <div className="flex-1 flex flex-col min-w-0">
        <header className="flex md:hidden h-16 items-center justify-between border-b bg-card px-4">
          <Button variant="ghost" size="icon" onClick={openMobileDrawer} aria-label="Open menu">
            <Menu className="h-5 w-5" aria-hidden="true" />
          </Button>
          <Link to="/" className="flex items-center gap-2 font-semibold">
            <ShieldCheck className="h-5 w-5 text-primary" aria-hidden="true" />
            <span>TruthLens AI</span>
          </Link>
          <Button
            variant="ghost"
            size="icon"
            onClick={toggleTheme}
            aria-label={`Switch to ${resolvedTheme === 'dark' ? 'light' : 'dark'} theme`}
          >
            {resolvedTheme === 'dark' ? (
              <Sun className="h-4 w-4" aria-hidden="true" />
            ) : (
              <Moon className="h-4 w-4" aria-hidden="true" />
            )}
          </Button>
        </header>

        <main id="main-content" tabIndex={-1} className="flex-1 p-4 sm:p-6 lg:p-8 max-w-7xl w-full mx-auto">
          <Outlet />
        </main>
      </div>
    </div>
  );
}

