<?php
declare(strict_types=1);

namespace BA;

/** Rotas simples: '/anime/{id}' → função. */
final class Router
{
    private array $routes = [];

    public function get(string $pattern, callable $fn): void
    {
        $this->add(['GET', 'HEAD'], $pattern, $fn);
    }

    public function post(string $pattern, callable $fn): void
    {
        $this->add(['POST'], $pattern, $fn);
    }

    public function any(string $pattern, callable $fn): void
    {
        $this->add(['GET', 'HEAD', 'POST'], $pattern, $fn);
    }

    private function add(array $methods, string $pattern, callable $fn): void
    {
        $regex = '#^' . preg_replace_callback('/\{(\w+)(?::([^}]+))?\}/', static fn($m) => '(?P<' . $m[1] . '>' . ($m[2] ?? '[^/]+') . ')', rtrim($pattern, '/') ?: '/') . '/?$#u';
        $this->routes[] = [$methods, $regex, $fn];
    }

    public function dispatch(string $method, string $path): void
    {
        $path = '/' . trim(rawurldecode($path), '/');
        $allowed = false;
        foreach ($this->routes as [$methods, $regex, $fn]) {
            if (!preg_match($regex, $path, $m)) {
                continue;
            }
            if (!in_array($method, $methods, true)) {
                $allowed = true;
                continue;
            }
            $params = array_filter($m, 'is_string', ARRAY_FILTER_USE_KEY);
            $fn(...array_values($params));
            return;
        }
        if ($allowed) {
            abort(405, 'Método não permitido');
        }
        abort(404);
    }
}
