<?php
	// Whether a POST comes from a page of this origin. Every component handler acts on the session cookie alone, and
	// SameSite=Lax does not stop a page on a sibling subdomain (the same site) from posting with that cookie.
	// The browser's Sec-Fetch-Site decides: only same-origin passes. A browser without it is judged by Origin, whose
	// host must be the request's Host (only the host name: behind a TLS proxy the scheme differs, and default ports are
	// left out). A POST with neither header is refused: every current browser sends at least Origin, and the JVM's call
	// to BackendEval.php sends Sec-Fetch-Site. The WebSocket handshake is judged the same way (SocketServer).
	// Neither header can be set by a page, so this needs Host to reach PHP as the browser sent it.
	class RequestOrigin
	{
		/** $server is $_SERVER. Only POST is checked: a GET is a page load or a download, never a component action. */
		static function allowed($server)
		{
			if (($server['REQUEST_METHOD'] ?? '') !== 'POST')
			{
				return true;
			}
			$site = (string)($server['HTTP_SEC_FETCH_SITE'] ?? '');
			if ($site !== '')
			{
				return $site === 'same-origin';
			}
			$origin = (string)($server['HTTP_ORIGIN'] ?? '');
			if ($origin === '')
			{
				return false;
			}
			$originHost = parse_url($origin, PHP_URL_HOST);
			$host = parse_url('http://'.(string)($server['HTTP_HOST'] ?? ''), PHP_URL_HOST);
			return is_string($originHost) && $originHost !== '' && is_string($host) && strcasecmp($originHost, $host) === 0;
		}

		/** Ends the request with 403, before a session is opened, when allowed() is false. */
		static function enforce()
		{
			if (self::allowed($_SERVER))
			{
				return;
			}
			error_log('Skylin: refused a POST from another origin: '.json_encode(array(
				'uri' => substr((string)($_SERVER['REQUEST_URI'] ?? ''), 0, 200),
				'sec-fetch-site' => substr((string)($_SERVER['HTTP_SEC_FETCH_SITE'] ?? ''), 0, 50),
				'origin' => substr((string)($_SERVER['HTTP_ORIGIN'] ?? ''), 0, 200),
				'host' => substr((string)($_SERVER['HTTP_HOST'] ?? ''), 0, 200),
			), JSON_UNESCAPED_SLASHES | JSON_INVALID_UTF8_SUBSTITUTE));
			http_response_code(403);
			exit(0);
		}
	}
?>
