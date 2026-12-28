package uz.kapitalbank.allocation.integration;

import java.util.List;

/**
 * Departments from the UMIDA org structure.
 */
public interface OrgStructureProvider {

    List<CodeName> departments();
}
