package com.campus.qa.parse;

import java.nio.file.Path;

/** Format-specific text extraction. Implementations keep page numbers and heading paths. */
public interface DocumentParser {

    ParsedDocument parse(Path file, String fileType) throws Exception;
}
