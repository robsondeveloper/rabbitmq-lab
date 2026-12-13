import {
  formatarBytes,
  formatarDuracao,
  formatarJson,
  formatarSegundos,
  larguraLatencia,
  mascarar,
  faixaStatus,
  formatarData,
} from './formatos';

describe('formatos', () => {
  it('formata durações em segundos para leitura humana', () => {
    expect(formatarSegundos(45)).toBe('45s');
    expect(formatarSegundos(125)).toBe('2min 5s');
    expect(formatarSegundos(3600)).toBe('1h');
    expect(formatarSegundos(259200)).toBe('3d');
    expect(formatarSegundos(0)).toBe('0s');
    expect(formatarSegundos(null)).toBe('—');
  });

  it('formata milissegundos conforme a escala', () => {
    expect(formatarDuracao(0.4212)).toBe('0.42 ms');
    expect(formatarDuracao(4.27)).toBe('4.3 ms');
    expect(formatarDuracao(1503.4)).toBe('1503 ms');
    expect(formatarDuracao(null)).toBe('—');
  });

  it('limita a barra de latência entre 2% e 100%', () => {
    expect(larguraLatencia(null)).toBe(0);
    expect(larguraLatencia(0.01)).toBe(2);
    expect(larguraLatencia(10_000)).toBe(100);
  });

  it('mascara valores sensíveis mantendo o começo', () => {
    expect(mascarar('eyJhbGciOiJSUzI1NiJ9')).toBe('eyJh••••');
    expect(mascarar('curto')).toBe('••••');
    expect(mascarar(null)).toBe('');
  });

  it('formata claims de data (segundos desde a época) e datas ISO', () => {
    expect(formatarData(null)).toBe('—');
    expect(formatarData(15_638_400)).toContain('1970'); // 1º de julho de 1970, longe da virada em qualquer fuso
    expect(formatarData('2026-12-12T15:04:05Z')).toContain('12/12/2026');
    expect(formatarData('não é data')).toBe('não é data');
  });

  it('classifica status HTTP para colorir 2xx, 401/403 e erros', () => {
    expect(faixaStatus(201)).toBe('ok');
    expect(faixaStatus(401)).toBe('negado');
    expect(faixaStatus(403)).toBe('negado');
    expect(faixaStatus(400)).toBe('erro');
    expect(faixaStatus(503)).toBe('erro');
    expect(faixaStatus(302)).toBe('neutro');
    expect(faixaStatus(null)).toBe('neutro');
  });

  it('indenta JSON e devolve textos comuns intactos', () => {
    expect(formatarJson('{"a":1}')).toBe('{\n  "a": 1\n}');
    expect(formatarJson('não é json')).toBe('não é json');
    expect(formatarJson(null)).toBe('');
  });

  it('formata bytes em base 1024', () => {
    expect(formatarBytes(512)).toBe('512 B');
    expect(formatarBytes(4096)).toBe('4,0 KB');
    expect(formatarBytes(11 * 1024 * 1024)).toBe('11,0 MB');
    expect(formatarBytes(null)).toBe('—');
  });
});
