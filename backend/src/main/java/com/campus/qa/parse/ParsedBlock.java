package com.campus.qa.parse;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A piece of extracted text together with its location (PDF page or heading path). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ParsedBlock {
    private Integer pageNo;
    private String heading;
    private String text;
}
