import { useRef } from "react";

type AutoFocus = ((event: Event) => void) | undefined;

/**
 * Puts the keyboard back where it was when a sheet or dialog closes. Radix returns focus to its Trigger only; ours
 * are often opened by a URL or a shortcut, with no Trigger, and focus then fell to the page body.
 */
export function useReturnFocus(onOpen: AutoFocus, onClose: AutoFocus) {
  const opener = useRef<HTMLElement | null>(null);
  return {
    onOpenAutoFocus: (event: Event) => {
      const el = document.activeElement; // Radix fires this before it moves the focus inside
      opener.current = el instanceof HTMLElement && el !== document.body ? el : null;
      onOpen?.(event);
    },
    onCloseAutoFocus: (event: Event) => {
      onClose?.(event);
      if (event.defaultPrevented || !opener.current?.isConnected) return;
      event.preventDefault();
      opener.current.focus();
    },
  };
}
