package io.github.ansonrock777.payments.architecture.fixture.algorithm;

import org.springframework.jdbc.core.simple.JdbcClient;

/** Breaks the rule on purpose, so AlgorithmPurityTest can prove that the rule works. */
public class ImpureAlgorithm {

    JdbcClient jdbc;
}
