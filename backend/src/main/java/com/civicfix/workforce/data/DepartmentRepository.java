package com.civicfix.workforce.data;

import com.civicfix.workforce.domain.Department;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DepartmentRepository extends JpaRepository<Department, Long> {}
