/** Lê um JSON digitado que precisa ser um objeto: o valor ou uma mensagem de erro amigável. */
export function lerInput(texto: string): { valor: unknown } | { erro: string } {
  try {
    const valor: unknown = JSON.parse(texto);
    if (typeof valor !== 'object' || valor === null || Array.isArray(valor)) {
      return {
        erro: 'O input precisa ser um objeto JSON, ex.: {"nome": "Cafeteira", "preco": 199.9}',
      };
    }
    return { valor };
  } catch (e) {
    return { erro: `O input não é um JSON válido: ${(e as Error).message}` };
  }
}
