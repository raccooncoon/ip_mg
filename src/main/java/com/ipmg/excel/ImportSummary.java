package com.ipmg.excel;

import java.io.Serializable;

public record ImportSummary(int ipsSaved, int policiesSaved) implements Serializable {}
