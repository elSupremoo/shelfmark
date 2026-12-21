package dev.supreme.shelfmark.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The React app uses real paths for the record view, so a reload or a shared link on such a
 * path has to return the app's index page rather than a 404.
 */
@Controller
class SpaController {

	@GetMapping({ "/records/{source}/{id}" })
	String recordView() {
		return "forward:/index.html";
	}

}
