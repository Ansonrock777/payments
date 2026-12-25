import { useEffect } from "react";

/** Next puts the title of the layout back after a page change, so ours is set again whenever it does. */
export function useTitle(title: string) {
  useEffect(() => {
    const full = `${title}, Payments console`;
    const apply = () => {
      if (document.title !== full) document.title = full;
    };
    apply();
    const observer = new MutationObserver(apply);
    observer.observe(document.head, { childList: true, subtree: true, characterData: true });
    return () => observer.disconnect();
  }, [title]);
}
