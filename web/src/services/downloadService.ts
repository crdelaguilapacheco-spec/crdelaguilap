export function downloadBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  setTimeout(() => {
    document.body.removeChild(a);
    URL.revokeObjectURL(url);
  }, 150);
}

export function exportTextAsFile(content: string, filename: string, mimeType = 'text/markdown;charset=utf-8'): void {
  const blob = new Blob([content], { type: mimeType });
  downloadBlob(blob, filename);
}

export async function downloadFileFromUrl(url: string, suggestedFilename?: string): Promise<{ filename: string; sizeBytes: number }> {
  try {
    const res = await fetch(url);
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const blob = await res.blob();
    const finalName = suggestedFilename || url.split('/').pop()?.split('?')[0] || `skillforge_download_${Date.now()}`;
    downloadBlob(blob, finalName);
    return { filename: finalName, sizeBytes: blob.size };
  } catch {
    // Direct link fallback
    const finalName = suggestedFilename || url.split('/').pop()?.split('?')[0] || `archivo_${Date.now()}`;
    const a = document.createElement('a');
    a.href = url;
    a.download = finalName;
    a.target = '_blank';
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    return { filename: finalName, sizeBytes: 0 };
  }
}
