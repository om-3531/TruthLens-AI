import { Monitor, Moon, Sun } from 'lucide-react';
import { useTheme, type ThemePreference } from '@/context/theme-context';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';

const THEME_OPTIONS: { value: ThemePreference; label: string; description: string; icon: typeof Sun }[] = [
  {
    value: 'system',
    label: 'System',
    description: 'Follow your operating system appearance automatically.',
    icon: Monitor,
  },
  {
    value: 'light',
    label: 'Light',
    description: 'Use a high-clarity light surface theme.',
    icon: Sun,
  },
  {
    value: 'dark',
    label: 'Dark',
    description: 'Use a low-glare dark surface theme.',
    icon: Moon,
  },
];

export function SettingsPage() {
  const { preference, resolvedTheme, setPreference } = useTheme();

  return (
    <div className="space-y-6 max-w-3xl">
      <div>
        <h1 className="text-2xl font-bold tracking-tight">Settings</h1>
        <p className="text-sm text-muted-foreground">
          Configure appearance and workspace preferences.
        </p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Color Scheme</CardTitle>
          <CardDescription>
            Currently rendering in <span className="font-medium text-foreground">{resolvedTheme}</span> mode.
          </CardDescription>
        </CardHeader>
        <CardContent>
          <fieldset className="space-y-3">
            <legend className="visually-hidden">Choose color scheme preference</legend>
            {THEME_OPTIONS.map((option) => {
              const Icon = option.icon;
              const checked = preference === option.value;
              return (
                <label
                  key={option.value}
                  htmlFor={`theme-${option.value}`}
                  className="flex cursor-pointer items-start gap-3 rounded-md border p-4 hover:bg-accent/50"
                >
                  <input
                    id={`theme-${option.value}`}
                    type="radio"
                    name="theme-preference"
                    value={option.value}
                    checked={checked}
                    onChange={() => setPreference(option.value)}
                    className="mt-1 h-4 w-4 accent-primary"
                  />
                  <div className="space-y-1">
                    <div className="flex items-center gap-2 text-sm font-medium">
                      <Icon className="h-4 w-4" aria-hidden="true" />
                      <span>
                        {option.label}
                        {option.value === 'system' ? ` (Currently ${resolvedTheme})` : ''}
                      </span>
                    </div>
                    <p className="text-xs text-muted-foreground">{option.description}</p>
                  </div>
                </label>
              );
            })}
          </fieldset>
        </CardContent>
      </Card>
    </div>
  );
}

