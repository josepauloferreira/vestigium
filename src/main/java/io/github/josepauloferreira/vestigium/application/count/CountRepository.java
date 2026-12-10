package io.github.josepauloferreira.vestigium.application.count;

import io.github.josepauloferreira.vestigium.domain.count.StockCount;

public interface CountRepository {
  void insert(StockCount count);
}
