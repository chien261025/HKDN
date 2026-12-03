import { useState, useEffect, useRef, useCallback } from 'react';

interface UseOtpInputProps {
  length?: number;
  initialCountdown?: number;
  isActive?: boolean;
  onComplete?: (code: string) => void;
}

export const useOtpInput = ({
  length = 6,
  initialCountdown = 180,
  isActive = false,
  onComplete,
}: UseOtpInputProps = {}) => {
  const [otpDigits, setOtpDigits] = useState<string[]>(() => Array(length).fill(''));
  const [countdown, setCountdown] = useState<number>(initialCountdown);
  const otpInputRefs = useRef<(HTMLInputElement | null)[]>([]);
  const digitsRef = useRef<string[]>(otpDigits);
  digitsRef.current = otpDigits;
  const onCompleteRef = useRef(onComplete);
  onCompleteRef.current = onComplete;

  // Bộ đếm thời gian hiệu lực OTP
  useEffect(() => {
    if (!isActive || countdown <= 0) return;
    const timer = setInterval(() => {
      setCountdown((prev) => Math.max(0, prev - 1));
    }, 1000);
    return () => clearInterval(timer);
  }, [isActive, countdown]);

  const handleOtpChange = useCallback(
    (index: number, value: string) => {
      if (!/^\d*$/.test(value)) return;

      const newOtp = [...digitsRef.current];
      newOtp[index] = value.slice(-1);
      digitsRef.current = newOtp;
      setOtpDigits(newOtp);

      if (value && index < length - 1) {
        otpInputRefs.current[index + 1]?.focus();
      }

      const fullCode = newOtp.join('');
      if (fullCode.length === length && !newOtp.includes('')) {
        onCompleteRef.current?.(fullCode);
      }
    },
    [length]
  );

  const handleOtpPaste = useCallback(
    (pasted: string) => {
      const cleanDigits = pasted.replace(/\D/g, '').split('').slice(0, length);
      const newOtp = [...digitsRef.current];
      cleanDigits.forEach((d, i) => {
        newOtp[i] = d;
      });
      digitsRef.current = newOtp;
      setOtpDigits(newOtp);

      if (cleanDigits.length === length) {
        onCompleteRef.current?.(cleanDigits.join(''));
      } else {
        otpInputRefs.current[cleanDigits.length]?.focus();
      }
    },
    [length]
  );

  const handleOtpKeyDown = useCallback(
    (index: number, e: React.KeyboardEvent<HTMLInputElement>) => {
      if (e.key === 'Backspace' && !otpDigits[index] && index > 0) {
        otpInputRefs.current[index - 1]?.focus();
      }
    },
    [otpDigits]
  );

  const resetOtp = useCallback(
    (newCountdown = 180) => {
      const empty = Array(length).fill('');
      digitsRef.current = empty;
      setOtpDigits(empty);
      setCountdown(newCountdown);
    },
    [length]
  );

  const focusFirst = useCallback(() => {
    setTimeout(() => {
      otpInputRefs.current[0]?.focus();
    }, 100);
  }, []);

  return {
    otpDigits,
    countdown,
    otpInputRefs,
    handleOtpChange,
    handleOtpPaste,
    handleOtpKeyDown,
    resetOtp,
    focusFirst,
    setCountdown,
  };
};
