package io.github.josepauloferreira.vestigium.application.foreman;

import io.github.josepauloferreira.vestigium.domain.foreman.Foreman;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ForemanService {
  private final ForemanRepository foremen;

  @Transactional
  public Foreman create(String name) {
    var foreman = Foreman.create(name);
    foremen.insert(foreman);
    return foreman;
  }

  @Transactional(readOnly = true)
  public Optional<Foreman> find(ForemanId id) {
    return foremen.findById(id);
  }

  @Transactional(readOnly = true)
  public List<Foreman> all() {
    return foremen.findAll();
  }
}
