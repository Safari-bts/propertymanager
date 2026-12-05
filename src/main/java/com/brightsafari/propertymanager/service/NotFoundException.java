package com.brightsafari.propertymanager.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Missing, or owned by another landlord: both are reported as 404 so ids leak nothing. */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class NotFoundException extends RuntimeException {
    public NotFoundException() { super("Not found"); }
}
