<?php
require_once "Component.php";
class Splitter extends Component
{
	private $groupLeft;
	private $groupRight;
	private $closedE = 'return false;';
	private $reverse = false;
	private $barStyle;
	private $width;
	
	public function __construct($name = null,$parentApp = null) 
	{
		parent::__construct();
		$this->groupLeft = new Group();
		$this->groupRight = new Group();
		$this->groupLeft->addClass('splitter-pane');
		$this->groupRight->addClass('splitter-pane');
	}
	
	function setClosedE($c)
	{
		$this->closedE  = Expression::toExpression($c);
		return $this;
	}
	
	function setClosed($c)
	{
		$this->closedE = Expression::flag($c);
		return $this;
	}
	
	function refreshState()
	{
		$this->refresh();//stub. Doing a full refresh of the splitter is complete overkill. Replace with proper class updates.
	}
	
	function toggle()
	{
		$this->setClosed(!$this->getClosed());
	}
	
	function getClosed()
	{
		return eval($this->closedE);
	}
	
	function render()
	{

		
		
		if (!$this->reverse)
		{
			/*
			$splitter = 'splitter';
			$bar = 'splitter_bar';
			$right = 'splitter_right';
			$button = 'splitter_button';
			if ($this->getClosed())
			{
				$splitter = $splitter.' splitter_closed';
				$bar = $bar.' splitter_bar_closed';
				$right = $right.' splitter_right_closed';
				$button = $button.' splitter_button_closed';
			}
			
			$id = $this->getFullId();
			return '<div class="'.$splitter.'" id="'.$id.'" '.$this->getStyleFull().'>
						<div class="splitter_left">'.$this->groupLeft->renderInContext($this->getContext()).'</div>
						<div class="'.$bar.'" id="'.$id.'_bar">
							<div class = "'.$button.'" id="'.$id.'_button" style="background-image: url(skylin/images/splitter_arrow.png)"></div>
						</div>
						<div class="'.$right.'" id="'.$id.'_right">'.$this->groupRight->renderInContext($this->getContext()).'</div>
					</div>';
			*/
			
			
			 $right = 'splitter_right'.$this->width;
			 $left = 'splitter_left'.$this->width;
			 $bar = 'splitter_bar'.$this->width;
			 $button = 'splitter_button';
			 if ($this->getClosed())
			 {
			 	 $right = $right.' splitter_right_closed';
			 	 $left = $left.' splitter_left_closed';
				 $bar = $bar.' splitter_bar_closed';
				 $button = $button.' splitter_button_closed';
			 }
			
			 $id = $this->getFullId();
			 
			// no white space between the two sides: they are inline blocks that together take the whole width
			return '<div class="new_splitter" id="'.$id.'">'
				.'<div class="'.$left.'" id="'.$id.'_left">'.$this->groupLeft->renderInContext($this->getContext()).'</div>'
				.'<div class="'.$bar.'" id="'.$id.'_bar" '.$this->barStyle.'>'
				.'<div class = "'.$button.'" id="'.$id.'_button" style="background-image: url(skylin/images/splitter_arrow.png)"></div>'
				.'</div>'
				.'<div class="'.$right.'" id="'.$id.'_right">'.$this->groupRight->renderInContext($this->getContext()).'</div>'
				.'</div>';
		}
		else
		{
			
			$splitter = 'splitter_reverse';
			$bar = 'splitter_bar_reverse'.$this->width;
			$left = 'splitter_left_reverse'.$this->width;
			$button = 'splitter_button_reverse';
			$right = 'splitter_right_reverse'.$this->width;
			if ($this->getClosed())
			{
				$splitter = $splitter.' splitter_closed_reverse';
				$bar = $bar.' splitter_bar_closed_reverse';
				$left = $left.' splitter_left_closed_reverse';
				$button = $button.' splitter_button_closed_reverse';
				$right = $right.' splitter_right_closed_reverse';
			}
			
			$id = $this->getFullId();
			return '<div class="'.$splitter.'" id="'.$id.'" '.$this->getStyleFull().'>
						<div class="'.$left.'" id="'.$id.'_left">'.$this->groupLeft->renderInContext($this->getContext()).'</div>
						<div class="'.$bar.'" id="'.$id.'_bar" '.$this->barStyle.'>
							<div class = "'.$button.'" id="'.$id.'_button_reverse" style="background-image: url(skylin/images/splitter_arrow.png)"></div>
						</div>
						<div class="'.$right.'" id="'.$id.'_right">'.$this->groupRight->renderInContext($this->getContext()).'</div>
					</div>';		
			
			//return $this->groupRight->renderInContext($this->getContext());			
		}
	}
	
	function getLeft()
	{
		return $this->groupLeft;
	}
	
	function getRight()
	{
		return $this->groupRight;
	}
	
	function reverse()
	{
		$this->reverse = true;
		return $this;
	}
	
	function setBarStyle($s)
	{
		$this->barStyle = 'style="'.$s.'"';
		return $this;
	}
	
	function setWidth($w)
	{
		$this->width = $w;
		return $this;
	}
}

if (isset($_POST['toggle'])) 
{
	require "InitRequest.php"; 
	$s = explode('x',$_POST['toggle'],5);
	//$s[3] not used yet.
	$splitter = Application::getApplication($s[1])->getComponent($s[2]);
	if ($splitter->getRendered())
	{
		$splitter->toggle();
	}
	//Response::info(Application::getApplication($s[1])->getComponent($s[2])->getFullId());
	Response::send();
}
?>