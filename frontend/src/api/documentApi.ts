import { ApiError, httpBlob, httpUpload, http, mockResult, useMock } from "./client";
import { requireMockRole } from "./mock";
import type { DocumentDonneur } from "./models";

/** Mêmes règles que le donor-service : PDF, PNG ou JPEG, 5 Mo au plus. */
export const DOCUMENT_TYPES = ["application/pdf", "image/png", "image/jpeg"];
export const DOCUMENT_MAX_BYTES = 5 * 1024 * 1024;

/** Vérification avant l'envoi, pour un message immédiat. Le serveur revérifie le vrai contenu du fichier. */
export function documentProblem(
  file: File,
): "documentTooBig" | "documentBadType" | "documentEmpty" | null {
  if (file.size === 0) return "documentEmpty";
  if (file.size > DOCUMENT_MAX_BYTES) return "documentTooBig";
  if (!DOCUMENT_TYPES.includes(file.type)) return "documentBadType";
  return null;
}

// Mode mock : les fichiers restent dans la mémoire du navigateur.
const mockFiles = new Map<number, Blob>();
const mockDocuments: DocumentDonneur[] = [];

export const documentApi = {
  /** GET /api/donors/me/documents : du plus récent au plus ancien. */
  list: () =>
    useMock
      ? mockResult(() => {
          requireMockRole("DONNEUR");
          return [...mockDocuments].sort((a, b) => b.dateDepot.localeCompare(a.dateDepot));
        })
      : http<DocumentDonneur[]>("/api/donors/me/documents"),

  /** POST /api/donors/me/documents (champ « fichier »). */
  upload: async (file: File) => {
    if (useMock) {
      const problem = documentProblem(file);
      if (problem) throw new ApiError(400, problem);
      return mockResult(() => {
        requireMockRole("DONNEUR");
        const doc: DocumentDonneur = {
          id: mockDocuments.length + 1,
          nomOriginal: file.name,
          typeMime: file.type,
          taille: file.size,
          dateDepot: new Date().toISOString(),
        };
        mockDocuments.push(doc);
        mockFiles.set(doc.id, file);
        return doc;
      });
    }
    const form = new FormData();
    form.append("fichier", file);
    return httpUpload<DocumentDonneur>("/api/donors/me/documents", form);
  },

  /** GET /api/donors/me/documents/{id} : le fichier, avec le JWT. */
  download: async (doc: DocumentDonneur): Promise<Blob> => {
    if (useMock) {
      const blob = mockFiles.get(doc.id);
      if (!blob) throw new ApiError(404, "error");
      return blob;
    }
    return httpBlob(`/api/donors/me/documents/${doc.id}`);
  },
};

/** Fait télécharger un Blob par le navigateur sous le nom d'origine. */
export function saveBlob(blob: Blob, name: string) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = name;
  document.body.appendChild(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}
