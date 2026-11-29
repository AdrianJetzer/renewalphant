import { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { motion } from 'motion/react';
import { anmelden } from '@/api/abfragen';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { sanft } from '@/lib/bewegung';

/** Anmeldung mit Passwort und Code aus der Authenticator-App (ADR-0003). */
export function Anmelden() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [passwort, setPasswort] = useState('');
  const [code, setCode] = useState('');
  const anmeldung = useMutation({
    mutationFn: () => anmelden(passwort, code),
    onSuccess: async () => {
      await queryClient.invalidateQueries();
      await navigate({ to: '/' });
    },
    // Ein Code gilt nur einmal: nach einem Fehlversuch den nächsten eingeben lassen.
    onError: () => setCode(''),
  });

  return (
    <div className="mx-auto flex min-h-screen max-w-md flex-col justify-center px-5 py-16">
      <motion.form
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.7, ease: sanft }}
        onSubmit={(e) => {
          e.preventDefault();
          anmeldung.mutate();
        }}
        className="rounded-[28px] bg-[#121016] p-7 text-[#ECE8F2] shadow-[0_30px_60px_-30px_rgba(18,16,22,0.7)] ring-1 ring-white/[0.06] sm:p-9 dark:bg-[#0B0A0E] dark:ring-white/10"
      >
        <h1 className="font-serif text-[40px] leading-none tracking-tight">
          Renewalphant<span className="text-violet-400">.</span>
        </h1>
        <p className="mt-3 text-[15px] text-stone-400">Mit Passwort und dem Code aus der Authenticator-App anmelden.</p>

        <div className="mt-8 space-y-5">
          <div className="space-y-2">
            <Label htmlFor="passwort" className="text-stone-300">Passwort</Label>
            <Input
              id="passwort"
              type="password"
              autoComplete="current-password"
              autoFocus
              required
              value={passwort}
              onChange={(e) => setPasswort(e.target.value)}
              className="border-white/15 bg-white/[0.04] text-[#ECE8F2]"
            />
          </div>
          <div className="space-y-2">
            <Label htmlFor="code" className="text-stone-300">Code</Label>
            <Input
              id="code"
              inputMode="numeric"
              autoComplete="one-time-code"
              pattern="[0-9]{6}"
              maxLength={6}
              required
              placeholder="123456"
              value={code}
              onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))}
              className="tabular border-white/15 bg-white/[0.04] text-lg tracking-[0.3em] text-[#ECE8F2] placeholder:text-stone-600"
            />
          </div>
        </div>

        {anmeldung.isError && (
          <p role="alert" className="mt-5 text-sm text-violet-300">
            {anmeldung.error.message}
          </p>
        )}

        <Button type="submit" disabled={anmeldung.isPending} className="mt-8 w-full rounded-full bg-violet-500 py-6 text-white hover:bg-violet-400">
          Anmelden
        </Button>
      </motion.form>
    </div>
  );
}
