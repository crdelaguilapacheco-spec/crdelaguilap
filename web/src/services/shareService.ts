export interface ShareOptions {
  title?: string;
  text?: string;
  url?: string;
  files?: File[];
}

export async function shareOrCopy(options: ShareOptions): Promise<{ shared: boolean; message: string }> {
  const shareData: ShareData = {};
  if (options.title) shareData.title = options.title;
  if (options.text) shareData.text = options.text;
  if (options.url) shareData.url = options.url;

  if (options.files && options.files.length > 0 && navigator.canShare && navigator.canShare({ files: options.files })) {
    shareData.files = options.files;
  }

  // 1. Try Web Share API (native mobile/desktop share sheet)
  if (navigator.share && (shareData.title || shareData.text || shareData.url || shareData.files)) {
    try {
      await navigator.share(shareData);
      return { shared: true, message: 'Compartido con éxito a través del sistema.' };
    } catch (err: unknown) {
      if (err instanceof Error && err.name === 'AbortError') {
        return { shared: false, message: 'Envío cancelado.' };
      }
      console.warn('Web Share failed, falling back to clipboard:', err);
    }
  }

  // 2. Fallback to Clipboard API
  const textToCopy = [options.title, options.text, options.url].filter(Boolean).join('\n\n');
  if (textToCopy) {
    try {
      await navigator.clipboard.writeText(textToCopy);
      return { shared: false, message: 'Enlace y contenido copiados al portapapeles.' };
    } catch {
      // 3. Fallback to execCommand
      const ta = document.createElement('textarea');
      ta.value = textToCopy;
      document.body.appendChild(ta);
      ta.select();
      document.execCommand('copy');
      document.body.removeChild(ta);
      return { shared: false, message: 'Copiado al portapapeles.' };
    }
  }

  return { shared: false, message: 'No se pudo compartir en este navegador.' };
}
