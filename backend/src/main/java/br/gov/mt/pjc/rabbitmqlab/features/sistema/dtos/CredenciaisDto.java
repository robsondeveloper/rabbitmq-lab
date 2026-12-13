package br.gov.mt.pjc.rabbitmqlab.features.sistema.dtos;

import java.util.List;

/** Endereços, usuários (com a senha de estudo: o objetivo é usar na CLI e na interface web) e comandos prontos. */
public record CredenciaisDto(List<EnderecoDto> enderecos, List<UsuarioDto> usuarios, String observacao, List<String> comandos) {

    public record UsuarioDto(String nome, String senha, String papel, String configure, String write, String read) {
    }
}
