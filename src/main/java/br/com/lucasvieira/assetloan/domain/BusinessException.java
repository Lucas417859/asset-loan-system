package br.com.lucasvieira.assetloan.domain;

/** Erro de regra de negocio/validacao com o status HTTP correspondente. */
public class BusinessException extends RuntimeException {
    private final int status;
    public BusinessException(int status, String message) { super(message); this.status = status; }
    public int status() { return status; }
    public static BusinessException badRequest(String m) { return new BusinessException(400, m); }
    public static BusinessException notFound(String m) { return new BusinessException(404, m); }
    public static BusinessException conflict(String m) { return new BusinessException(409, m); }
}
