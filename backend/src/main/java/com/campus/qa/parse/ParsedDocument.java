package com.campus.qa.parse;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class ParsedDocument {
    private List<ParsedBlock> blocks = new ArrayList<>();
    private int pageCount;
}
