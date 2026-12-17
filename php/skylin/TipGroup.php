<?php
	require_once "Group.php";
	/**
	 * A Group with a tooltip made of Skylin components. setTooltip($com) takes any component (a Group of labels and
	 * fields, a Table, ...). It is rendered hidden inside the TipGroup's element, in the TipGroup's context (the same
	 * row), so it stays a live component: refresh() it, or the TipGroup, like any other.
	 *
	 * While the pointer is over the TipGroup, skylin-postcontent.js shows the tooltip in the black tooltip box next to
	 * the pointer and moves it along; it hides it again when the pointer leaves. Over nested TipGroups only the innermost
	 * tooltip shows. The box ignores the pointer, so what it holds is for reading, not clicking.
	 *
	 * deferTooltip() renders the tooltip only when the pointer first rests on the group: the box shows "Loading..." while
	 * the browser asks the server for it (deferredRender), and keeps the result until the group is refreshed.
	 * alwaysReload() asks again on every hover. setOnDeferredRenderE runs on the server just before such a render.
	 */
	class TipGroup extends Group
	{
		private $tooltip;
		private $deferred = false;
		private $alwaysReload = false;
		private $onDeferredRenderE;

		/** The component shown as the tooltip, or null for none. */
		function setTooltip($com)
		{
			$this->tooltip = $com;
			return $this;
		}

		function getTooltip()
		{
			return $this->tooltip;
		}

		/** Renders the tooltip on the server only when the pointer rests on the group, instead of with the group. */
		function deferTooltip()
		{
			$this->deferred = true;
			return $this;
		}

		/** Renders a deferred tooltip again on every hover, instead of once until the group is refreshed. Defers it. */
		function alwaysReload()
		{
			$this->deferred = true;
			$this->alwaysReload = true;
			return $this;
		}

		function isDeferred()
		{
			return $this->deferred;
		}

		/**
		 * Code or a closure run on the server before each deferred render of the tooltip, with the group's row in its
		 * context like any handler: to load what the tooltip shows. Only when the tooltip is deferred.
		 */
		function setOnDeferredRenderE($e)
		{
			$this->onDeferredRenderE = Expression::toExpression($e);
			return $this;
		}

		/** A TipGroup needs its own element: it is what the pointer hovers. */
		function noTag()
		{
			throw new LogicException('A TipGroup cannot be noTag(): the pointer hovers its element');
		}

		protected function groupClasses()
		{
			return $this->getClasses('sky-group sky-TipGroup');
		}

		protected function renderAfterChildren($context)
		{
			if (is_null($this->tooltip))
			{
				return '';
			}
			$id = $this->getRenderId().'_tip';
			if ($this->deferred)
			{
				return '<div class="sky-TipGroup_tip" id="'.$id.'" data-defer="'.($this->alwaysReload ? 'always' : 'once').'">'
					.'<div class="sky-TipGroup_loading">Loading...</div><div class="sky-TipGroup_body" id="'.$id.'body"></div></div>';
			}
			return '<div class="sky-TipGroup_tip" id="'.$id.'">'.$this->tooltip->renderInContext($context).'</div>';
		}

		/**
		 * The browser asks for a deferred tooltip: the group on row $linkId runs setOnDeferredRenderE and renders the
		 * tooltip into its box. A box whose group is not rendered, or whose row is gone, gets nothing, so it hides.
		 */
		function deferredRender($linkId)
		{
			$id = 'x'.$this->a()->getApplicationId().'x'.$this->getId().'x'.$linkId.'_tipbody';
			$body = '';
			$rowGone = false;
			// a group drawn on a row finds that row again by its link id; one off the rows has none to find
			if (!java_is_null($this->c($this->getRowVarName())))
			{
				$row = $this->r()->getView()->getRowByLinkId($linkId);
				$rowGone = java_is_null($row);
				if (!$rowGone)
				{
					$this->setContextParam($this->getRowVarName(), $row);
				}
			}
			if ($this->deferred && !is_null($this->tooltip) && !$rowGone && $this->getRendered())
			{
				if (!is_null($this->onDeferredRenderE))
				{
					eval($this->onDeferredRenderE);
				}
				$context = $this->getContext();
				$context['parent'] = $this;
				$body = $this->tooltip->renderInContext($context);
			}
			Response::addMessage('setdiv', $id.'-<div class="sky-TipGroup_body" id="'.$id.'">'.$body.'</div>');
		}
	}

	if (isset($_POST['tipGroup']))
	{
		require "InitRequest.php";
		$s = explode('x', $_POST['tipGroup'], 4);
		$group = Application::getApplication($s[1])->getComponent($s[2]);
		if ($group instanceof TipGroup)
		{
			$group->deferredRender($s[3]);
		}
		Response::send();
	}
?>
