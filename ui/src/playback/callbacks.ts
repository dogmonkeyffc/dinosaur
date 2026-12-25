export interface Callbacks {
  status: (message: string) => void;
  error: (message: string) => void;
  notify: (message: string) => void;
  back: () => void;
  next: (id: number) => void;
}
