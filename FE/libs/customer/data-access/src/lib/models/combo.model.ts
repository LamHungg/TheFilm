export interface FnbCombo {
  id: string;
  name: string;
  description: string;
  price: number;
  imageUrl: string;
  category: 'COMBO' | 'POPCORN' | 'DRINK' | 'SNACK';
  productCode?: string;
  unitCode?: string;
  availableQuantity?: number | null;
  quantity: number;
}
